package br.com.cactusdigital.erp.loja.service;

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
    private final TransactionTemplate transacao;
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
        for (IntegracaoEstoque item : integracaoRepository
                .findTop200BySituacaoNotOrderByTentativasAscIdAsc(SituacaoIntegracao.ENVIADO)) {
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
        for (IntegracaoFinanceira item : financeiraRepository
                .findTop200BySituacaoNotOrderByTentativasAscIdAsc(SituacaoIntegracao.ENVIADO)) {
            boolean lancar = item.getTipo() == TipoIntegracaoFinanceira.LANCAR;
            if (!lancar && financeiraRepository.findByPedidoIdAndTipo(item.getPedidoId(), TipoIntegracaoFinanceira.LANCAR)
                    .map(l -> l.getSituacao() != SituacaoIntegracao.ENVIADO).orElse(false)) {
                continue;
            }
            item.setTentativas(item.getTentativas() + 1);
            item.setSituacao(SituacaoIntegracao.PENDENTE);
            IntegracaoFinanceira atual = financeiraRepository.save(item);
            Resultado r = tentar(atual.getPedidoId(), () -> {
                if (lancar) {
                    erp.lancarTitulo(atual.getPedidoId(), atual.getEmpresaId(), atual.getClienteErpId(), atual.getValor(),
                            atual.getDataEmissao(), atual.getDataVencimento());
                } else if (atual.getTipo() == TipoIntegracaoFinanceira.REDUZIR) {
                    erp.ajustarTitulo(atual.getPedidoId(), atual.getValor());
                } else {
                    erp.cancelarTitulo(atual.getPedidoId());
                }
            });
            atual.setSituacao(r.situacao());
            atual.setUltimoErro(r.erro());
            financeiraRepository.save(atual);
        }
    }

    private record Resultado(SituacaoIntegracao situacao, String erro) {
    }

    private Resultado tentar(Long pedidoId, Runnable lancamento) {
        try {
            lancamento.run();
            return new Resultado(SituacaoIntegracao.ENVIADO, null);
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
                BigDecimal disponivel = erp.saldoDisponivel(produtoErp, depositoId);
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
