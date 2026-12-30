package br.com.cactusdigital.erp.loja.service;

import java.util.Comparator;
import br.com.cactusdigital.erp.common.agendamento.TarefaUnica;
import br.com.cactusdigital.erp.loja.client.ErpClient;
import br.com.cactusdigital.erp.loja.entity.IntegracaoEstoque;
import br.com.cactusdigital.erp.loja.entity.IntegracaoFinanceira;
import br.com.cactusdigital.erp.loja.entity.Loja;
import br.com.cactusdigital.erp.loja.entity.SituacaoIntegracao;
import br.com.cactusdigital.erp.loja.entity.TipoIntegracaoFinanceira;
import br.com.cactusdigital.erp.loja.entity.TipoIntegracaoEstoque;
import br.com.cactusdigital.erp.loja.entity.VarianteProdutoLoja;
import br.com.cactusdigital.erp.loja.repository.IntegracaoEstoqueRepository;
import br.com.cactusdigital.erp.loja.repository.LojaRepository;
import br.com.cactusdigital.erp.loja.repository.VarianteProdutoLojaRepository;
import java.math.BigDecimal;
import java.util.concurrent.locks.ReentrantLock;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.HttpClientErrorException;

/**
 * Modo canal: envia ao ERP as vendas/estornos pendentes e depois traz preço e saldo. Envio e leitura são
 * serializados de propósito — se um movimento fosse enviado entre a leitura do saldo e a conta dos pendentes, a
 * venda sumiria dos dois lados. Vale para <b>uma instância</b> do serviço; com réplicas, exigir lock distribuído.
 * As chamadas HTTP ficam fora de transação.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ErpSincronizacaoService {

    private final ErpClient erp;
    private final IntegracaoEstoqueRepository integracaoRepository;
    private final br.com.cactusdigital.erp.loja.repository.IntegracaoFinanceiraRepository financeiraRepository;
    private final LojaRepository lojaRepository;
    private final VarianteProdutoLojaRepository varianteRepository;
    private final br.com.cactusdigital.erp.loja.repository.PedidoRepository pedidoRepository;
    private final TransactionTemplate transacao;
    private final br.com.cactusdigital.erp.loja.repository.DevolucaoRepository devolucaoRepository;
    private final br.com.cactusdigital.erp.loja.repository.DevolucaoItemRepository devolucaoItemRepository;
    private final ReentrantLock trava = new ReentrantLock();

    @TarefaUnica("erp-sincronizacao")
    @Scheduled(cron = "${cactus.loja.erp.sincronizacao-cron:0 */5 * * * *}")
    public void sincronizarTudo() {
        trava.lock();
        try {
            enviarPendentes();
            enviarTitulos();
            for (Loja loja : lojaRepository.findByDepositoErpIdNotNull()) {
                atualizarCatalogo(loja.getId(), loja.getDepositoErpId());
            }
        } finally {
            trava.unlock();
        }
    }

    /** @return quantas variantes foram atualizadas */
    public int sincronizarLoja(Long lojaId, Long depositoId) {
        trava.lock();
        try {
            enviarPendentes();
            enviarTitulos();
            return depositoId == null ? 0 : atualizarCatalogo(lojaId, depositoId);
        } finally {
            trava.unlock();
        }
    }

    private void enviarPendentes() {
        // saídas antes dos estornos: a ordem por tentativas pode trazer o estorno antes da saída que falhou
        for (IntegracaoEstoque item : integracaoRepository
                .findTop200BySituacaoNotOrderByTentativasAscIdAsc(SituacaoIntegracao.ENVIADO).stream()
                .sorted(Comparator.comparing((IntegracaoEstoque i) -> i.getTipo() != TipoIntegracaoEstoque.SAIDA))
                .toList()) {
            boolean saida = item.getTipo() == TipoIntegracaoEstoque.SAIDA;
            // o estorno só faz sentido depois que a saída entrou
            if (!saida && integracaoRepository.findByItemPedidoIdAndTipo(item.getItemPedidoId(), TipoIntegracaoEstoque.SAIDA)
                    .map(s -> s.getSituacao() != SituacaoIntegracao.ENVIADO).orElse(false)) {
                continue;
            }
            // conta a tentativa antes de chamar: se o processo cair no meio, ninguém assume que não foi lançado
            item.setTentativas(item.getTentativas() + 1);
            item.setSituacao(SituacaoIntegracao.PENDENTE);
            IntegracaoEstoque atual = integracaoRepository.save(item);
            Resultado r = tentar(atual.getPedidoId(), () -> erp.lancarMovimento(saida, atual.getProdutoErpId(),
                    atual.getDepositoErpId(), atual.getQuantidade(), atual.getItemPedidoId()));
            atual.setSituacao(r.situacao());
            atual.setUltimoErro(r.erro());
            integracaoRepository.save(atual);
        }
    }

    private void enviarTitulos() {
        // quem é pré-requisito vai primeiro, senão o dependente só sairia na rodada seguinte
        for (IntegracaoFinanceira item : financeiraRepository
                .findTop200BySituacaoNotOrderByTentativasAscIdAsc(SituacaoIntegracao.ENVIADO).stream()
                .sorted(Comparator.comparingInt((IntegracaoFinanceira i) -> etapa(i.getTipo())))
                .toList()) {
            // ajuste e cancelamento só depois que o lançamento de origem chegou
            TipoIntegracaoFinanceira origem = switch (item.getTipo()) {
                case CANCELAR, REDUZIR, BAIXAR -> TipoIntegracaoFinanceira.LANCAR;
                case CANCELAR_VENDA, REDUZIR_VENDA -> TipoIntegracaoFinanceira.VENDA;
                case LANCAR, VENDA, TAXA_ENTREGADOR -> null;
            };
            if (origem != null && financeiraRepository.findByPedidoIdAndTipo(item.getPedidoId(), origem)
                    .map(l -> l.getSituacao() != SituacaoIntegracao.ENVIADO).orElse(false)) {
                continue;
            }
            // a baixa quita o saldo: a redução por devolução precisa chegar antes
            if (item.getTipo() == TipoIntegracaoFinanceira.BAIXAR
                    && financeiraRepository.findByPedidoIdAndTipo(item.getPedidoId(), TipoIntegracaoFinanceira.REDUZIR)
                            .map(r -> r.getSituacao() != SituacaoIntegracao.ENVIADO).orElse(false)) {
                continue;
            }
            item.setTentativas(item.getTentativas() + 1);
            item.setSituacao(SituacaoIntegracao.PENDENTE);
            IntegracaoFinanceira atual = financeiraRepository.save(item);
            Resultado r = tentar(atual.getPedidoId(), () -> {
                switch (atual.getTipo()) {
                    case LANCAR -> erp.lancarTitulo(atual.getPedidoId(), atual.getEmpresaId(), atual.getClienteErpId(),
                            atual.getValor(), atual.getDataEmissao(), atual.getDataVencimento());
                    case REDUZIR -> erp.ajustarTitulo(atual.getPedidoId(), atual.getValor());
                    case CANCELAR -> erp.cancelarTitulo(atual.getPedidoId());
                    case BAIXAR -> erp.receberTitulo(atual.getPedidoId(), atual.getContaBancariaId(), atual.getDataEmissao());
                    case TAXA_ENTREGADOR -> erp.pagarTaxaEntregador(atual.getPedidoId(), atual.getEmpresaId(),
                            atual.getContaBancariaId(), atual.getValor(), atual.getDataEmissao());
                    case VENDA -> erp.lancarVenda(montarVenda(atual));
                    case CANCELAR_VENDA -> erp.cancelarVenda(atual.getPedidoId());
                    case REDUZIR_VENDA -> erp.ajustarVenda(atual.getPedidoId(), atual.getValor(), itensRestantes(atual));
                }
            });
            atual.setSituacao(r.situacao());
            atual.setUltimoErro(r.erro());
            financeiraRepository.save(atual);
        }
    }

    private static int etapa(TipoIntegracaoFinanceira tipo) {
        return switch (tipo) {
            case LANCAR, VENDA -> 0;
            default -> 1;
            case BAIXAR -> 2;
        };
    }

    private ErpClient.Venda montarVenda(br.com.cactusdigital.erp.loja.entity.IntegracaoFinanceira item) {
        return transacao.execute(t -> {
            var pedido = pedidoRepository.findById(item.getPedidoId()).orElseThrow();
            var loja = lojaRepository.findById(item.getLojaId()).orElseThrow();
            var vinculo = loja.vinculoVenda();
            if (!vinculo.completo() || loja.getDepositoErpId() == null) {
                throw new VendaIncompleta("Integração de vendas incompleta na loja");
            }
            var itens = pedido.getItens().stream().map(i -> {
                return new ErpClient.ItemVenda(produtoErp(i), loja.getDepositoErpId(), i.getQuantidade(),
                        i.getPrecoUnitario());
            }).toList();
            return new ErpClient.Venda(pedido.getId(), item.getEmpresaId(), item.getClienteErpId(), vinculo.vendedorId(),
                    vinculo.condicoesPagamentoId(), vinculo.notaFiscalTipoId(), vinculo.formaPagamentoId(),
                    item.getDataEmissao(), pedido.getValorFrete() == null ? BigDecimal.ZERO : pedido.getValorFrete(),
                    item.getValor(), itens);
        });
    }

    private java.util.List<ErpClient.ItemVenda> itensRestantes(
            br.com.cactusdigital.erp.loja.entity.IntegracaoFinanceira item) {
        return transacao.execute(t -> {
            var pedido = pedidoRepository.findById(item.getPedidoId()).orElseThrow();
            var loja = lojaRepository.findById(item.getLojaId()).orElseThrow();
            var devolvido = new java.util.HashMap<Long, BigDecimal>();
            devolucaoRepository.findByPedidoId(item.getPedidoId())
                    .ifPresent(d -> devolucaoItemRepository.findByDevolucaoId(d.getId())
                            .forEach(i -> devolvido.put(i.getItemPedidoId(), i.getQuantidade())));
            return pedido.getItens().stream()
                    .map(i -> new ErpClient.ItemVenda(produtoErp(i), loja.getDepositoErpId(),
                            i.getQuantidade().subtract(devolvido.getOrDefault(i.getId(), BigDecimal.ZERO)),
                            i.getPrecoUnitario()))
                    .filter(i -> i.quantidade().signum() > 0)
                    .toList();
        });
    }

    private Long produtoErp(br.com.cactusdigital.erp.loja.entity.ItemPedido i) {
        Long produto = i.getProdutoErpIdSnapshot() != null ? i.getProdutoErpIdSnapshot()
                : varianteRepository.findById(i.getVarianteProdutoLojaId()).map(v -> v.getProdutoErpId()).orElse(null);
        if (produto == null) {
            throw new VendaIncompleta("Item sem produto do ERP: " + i.getSkuSnapshot());
        }
        return produto;
    }

    private static final class VendaIncompleta extends RuntimeException {
        VendaIncompleta(String mensagem) {
            super(mensagem);
        }
    }

    private record Resultado(SituacaoIntegracao situacao, String erro) {
    }

    private Resultado tentar(Long pedidoId, Runnable lancamento) {
        try {
            lancamento.run();
            return new Resultado(SituacaoIntegracao.ENVIADO, null);
        } catch (VendaIncompleta e) {
            return new Resultado(SituacaoIntegracao.REJEITADO, resumir(e.getMessage()));
        } catch (HttpClientErrorException e) {
            // 401/403/429 são problema de acesso, não recusa do lançamento
            int status = e.getStatusCode().value();
            boolean acesso = status == 401 || status == 403 || status == 429;
            return new Resultado(acesso ? SituacaoIntegracao.PENDENTE : SituacaoIntegracao.REJEITADO, resumir(e.getMessage()));
        } catch (RuntimeException e) {
            log.warn("ERP indisponível ao integrar o pedido {}: {}", pedidoId, e.getMessage());
            return new Resultado(SituacaoIntegracao.PENDENTE, resumir(e.getMessage()));
        }
    }

    private int atualizarCatalogo(Long lojaId, Long depositoId) {
        int atualizadas = 0;
        for (Long varianteId : varianteRepository.idsVinculadosAoErp(lojaId)) {
            try {
                Long produtoErp = varianteRepository.findById(varianteId).orElseThrow().getProdutoErpId();
                // inativo ou excluído no ERP sai de venda, mesmo com saldo no depósito
                BigDecimal disponivel = erp.inativoOuExcluido(produtoErp) ? BigDecimal.ZERO
                        : erp.saldoDisponivel(produtoErp, depositoId);
                BigDecimal preco = erp.produto(produtoErp).map(ErpClient.Produto::valorVenda).orElse(null);
                transacao.executeWithoutResult(t -> aplicar(varianteId, disponivel, preco));
                atualizadas++;
            } catch (RuntimeException e) {
                log.warn("Falha ao atualizar a variante {} a partir do ERP: {}", varianteId, e.getMessage());
            }
        }
        return atualizadas;
    }

    private void aplicar(Long varianteId, BigDecimal disponivelErp, BigDecimal precoErp) {
        VarianteProdutoLoja variante = varianteRepository.buscarParaAtualizarEstoque(varianteId).orElseThrow();
        BigDecimal quantidade = disponivelErp.subtract(integracaoRepository.saidasPendentes(varianteId));
        // nunca abaixo do que já está prometido a carrinhos e pedidos em aberto
        variante.setEstoqueQuantidade(quantidade.max(variante.getEstoqueReservado()).max(BigDecimal.ZERO));
        if (precoErp != null && precoErp.signum() > 0) {
            variante.setPrecoVenda(precoErp);
        }
    }

    private static String resumir(String erro) {
        return erro == null ? null : erro.substring(0, Math.min(500, erro.length()));
    }
}
