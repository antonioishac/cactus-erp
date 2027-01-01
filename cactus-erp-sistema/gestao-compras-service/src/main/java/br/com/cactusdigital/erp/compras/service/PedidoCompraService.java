package br.com.cactusdigital.erp.compras.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.common.jpa.PaginatedFetchSupport;
import br.com.cactusdigital.erp.compras.client.CadastroClient;
import br.com.cactusdigital.erp.compras.client.FinanceiroClient;
import br.com.cactusdigital.erp.compras.client.GerarContasPagarClientRequest;
import br.com.cactusdigital.erp.compras.client.ParcelaFinanceiroClientRequest;
import br.com.cactusdigital.erp.compras.dto.GerarPedidoDeCotacaoRequest;
import br.com.cactusdigital.erp.compras.dto.PedidoCompraItemRequest;
import br.com.cactusdigital.erp.compras.dto.PedidoCompraItemResponse;
import br.com.cactusdigital.erp.compras.dto.PedidoCompraRequest;
import br.com.cactusdigital.erp.compras.dto.PedidoCompraResponse;
import br.com.cactusdigital.erp.compras.entity.CotacaoCompra;
import br.com.cactusdigital.erp.compras.entity.FornecedorCotacao;
import br.com.cactusdigital.erp.compras.entity.FornecedorCotacaoItem;
import br.com.cactusdigital.erp.compras.entity.OrigemPedidoCompra;
import br.com.cactusdigital.erp.compras.entity.PedidoCompra;
import br.com.cactusdigital.erp.compras.entity.PedidoCompraItem;
import br.com.cactusdigital.erp.compras.entity.SituacaoImportacaoNfe;
import br.com.cactusdigital.erp.compras.entity.SituacaoPedidoCompra;
import br.com.cactusdigital.erp.compras.event.ContabilizacaoSolicitadaEvent;
import br.com.cactusdigital.erp.compras.repository.ImportacaoNfeRepository;
import br.com.cactusdigital.erp.compras.exception.ComprasErrorCode;
import br.com.cactusdigital.erp.compras.mapper.ComprasMapper;
import br.com.cactusdigital.erp.compras.repository.PedidoCompraItemRepository;
import br.com.cactusdigital.erp.compras.repository.PedidoCompraRepository;
import br.com.cactusdigital.erp.compras.repository.RecebimentoCompraRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Máquina de estados do pedido de compra: {@code RASCUNHO} → (enviar) →
 * {@code AGUARDANDO_APROVACAO} (só se {@code valorTotal} excede
 * {@code ConfiguracaoComprasEmpresa.limiteAprovacaoPedido}) ou direto {@code ENVIADO} →
 * (recebimento parcial/total, ver {@code RecebimentoCompraService}) →
 * {@code PARCIALMENTE_RECEBIDO}/{@code RECEBIDO_TOTAL}. {@code CANCELADO} alcançável de
 * qualquer situação anterior a receber algo.
 * <p>
 * {@code aprovadorId}/{@code dataAprovacao} são setados a partir do JWT de quem chama
 * {@link #aprovar} — nunca vêm do corpo da requisição (mais seguro que o
 * {@code aprovadorId} client-supplied do {@code EstoqueMovimentoRequest} no
 * controle-estoque-service; não retrofita o Estoque agora, só não repete o padrão aqui).
 */
@Service
@RequiredArgsConstructor
public class PedidoCompraService {

    private final PedidoCompraRepository repository;
    private final PedidoCompraItemRepository itemRepository;
    private final RequisicaoCompraService requisicaoCompraService;
    private final CotacaoCompraService cotacaoCompraService;
    private final ConfiguracaoComprasEmpresaService configuracaoService;
    private final FinanceiroClient financeiroClient;
    private final ImportacaoNfeRepository importacaoRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final ComprasMapper mapper;
    private final CadastroClient cadastroClient;
    private final RecebimentoCompraRepository recebimentoRepository;
    private final PlatformTransactionManager transactionManager;

    /** Depois disso um recebimento abandonado (processo caiu no meio) pode ser descartado. */
    private static final Duration VALIDADE_RECEBIMENTO = Duration.ofMinutes(15);

    @Transactional(readOnly = true)
    public Page<PedidoCompraResponse> listar(Long fornecedorId, boolean atrasados, Pageable pageable) {
        Page<PedidoCompra> pagina = atrasados
                ? repository.atrasados(fornecedorId, LocalDate.now(),
                        List.of(SituacaoPedidoCompra.ENVIADO, SituacaoPedidoCompra.PARCIALMENTE_RECEBIDO), pageable)
                : fornecedorId != null
                        ? repository.findByFornecedorId(fornecedorId, pageable)
                        : repository.findAll(pageable);
        return PaginatedFetchSupport.comColecoesCarregadas(
                pagina, PedidoCompra::getId, repository::buscarComItens, mapper::toResponse);
    }

    @Transactional(readOnly = true)
    public PedidoCompraResponse buscarPorId(Long id) {
        return mapper.toResponse(buscarEntidade(id));
    }

    /** NF-e que deram entrada neste pedido: os títulos delas são achados no financeiro por importação. */
    @Transactional(readOnly = true)
    public java.util.List<Long> importacoesNfe(Long pedidoId) {
        buscarEntidade(pedidoId);
        return importacaoRepository.idsDoPedido(pedidoId);
    }

    /** O que já foi pedido e não chegou; rascunho não conta. */
    @Transactional(readOnly = true)
    public java.util.List<br.com.cactusdigital.erp.compras.dto.ProdutoEmPedidoResponse> pendentesPorProduto(Long empresaId) {
        return itemRepository.pendentesPorProduto(empresaId, java.util.List.of(
                SituacaoPedidoCompra.AGUARDANDO_APROVACAO, SituacaoPedidoCompra.ENVIADO,
                SituacaoPedidoCompra.PARCIALMENTE_RECEBIDO));
    }

    /** Rascunho e cancelado não contam como fornecedor conhecido. */
    @Transactional(readOnly = true)
    public java.util.List<br.com.cactusdigital.erp.compras.dto.UltimaCompraResponse> ultimasCompras(Long empresaId) {
        return itemRepository.ultimasCompras(empresaId, java.util.List.of(
                SituacaoPedidoCompra.AGUARDANDO_APROVACAO, SituacaoPedidoCompra.ENVIADO,
                SituacaoPedidoCompra.PARCIALMENTE_RECEBIDO, SituacaoPedidoCompra.RECEBIDO_TOTAL));
    }

    public PedidoCompraResponse criar(PedidoCompraRequest request) {
        cadastroClient.exigirFornecedor(request.fornecedorId()); // fora da transação: não retém conexão
        cadastroClient.exigirColaborador(request.colaboradorId());
        return new TransactionTemplate(transactionManager).execute(status -> gravar(request));
    }

    private PedidoCompraResponse gravar(PedidoCompraRequest request) {
        PedidoCompra pedido = PedidoCompra.builder()
                .empresaId(request.empresaId())
                .tipo(request.tipo())
                .fornecedorId(request.fornecedorId())
                .colaboradorId(request.colaboradorId())
                .origemTipo(request.origemTipo())
                .origemId(request.origemId())
                .dataPedido(request.dataPedido())
                .dataPrevistaEntrega(request.dataPrevistaEntrega())
                .dataPrevisaoPagamento(request.dataPrevisaoPagamento())
                .localEntrega(request.localEntrega())
                .localCobranca(request.localCobranca())
                .contato(request.contato())
                .tipoFrete(request.tipoFrete())
                .indicadorPagamento(request.indicadorPagamento())
                .quantidadeParcelas(request.quantidadeParcelas())
                .diaPrimeiroVencimento(request.diaPrimeiroVencimento())
                .intervaloEntreParcelas(request.intervaloEntreParcelas())
                .diaFixoParcela(request.diaFixoParcela())
                .valorFrete(request.valorFrete())
                .valorSeguro(request.valorSeguro())
                .valorOutrasDespesas(request.valorOutrasDespesas())
                .situacao(SituacaoPedidoCompra.RASCUNHO)
                .observacao(request.observacao())
                .build();
        pedido = repository.save(pedido);

        marcarOrigemComoPedidoGerada(request.origemTipo(), request.origemId(), request.empresaId());
        return mapper.toResponse(pedido);
    }

    /** Copia os itens do fornecedor vencedor de uma cotação pra um pedido novo (em
     * RASCUNHO) — a cotação vira FINALIZADA e a requisição de origem vira PEDIDO_GERADO. */
    public PedidoCompraResponse gerarAPartirDeCotacao(Long cotacaoId, Long fornecedorCotacaoId, GerarPedidoDeCotacaoRequest request) {
        TransactionTemplate transacao = new TransactionTemplate(transactionManager);
        List<Long> produtoIds = transacao.execute(status -> cotacaoCompraService
                .buscarFornecedorCotacao(cotacaoId, fornecedorCotacaoId).getItens().stream()
                .map(FornecedorCotacaoItem::getProdutoId).distinct().toList());
        produtoIds.forEach(cadastroClient::buscarProduto); // fora da transação: não retém conexão
        cadastroClient.exigirProdutosAtivos(produtoIds);
        return transacao.execute(status -> criarDeCotacao(cotacaoId, fornecedorCotacaoId, request));
    }

    private PedidoCompraResponse criarDeCotacao(Long cotacaoId, Long fornecedorCotacaoId, GerarPedidoDeCotacaoRequest request) {
        cotacaoCompraService.bloquearAberta(cotacaoId);
        FornecedorCotacao fornecedorCotacao = cotacaoCompraService.buscarFornecedorCotacao(cotacaoId, fornecedorCotacaoId);
        if (fornecedorCotacao.getItens().isEmpty()) {
            throw new BusinessException(ComprasErrorCode.COTACAO_SEM_ITENS);
        }
        CotacaoCompra cotacao = fornecedorCotacao.getCotacao();

        PedidoCompra pedido = PedidoCompra.builder()
                .empresaId(request.empresaId())
                .tipo(request.tipo())
                .fornecedorId(fornecedorCotacao.getFornecedorId())
                .colaboradorId(cotacao.getRequisicao().getColaboradorId())
                .origemTipo(OrigemPedidoCompra.COTACAO)
                .origemId(cotacaoId)
                .dataPedido(LocalDate.now())
                .situacao(SituacaoPedidoCompra.RASCUNHO)
                .build();
        CondicaoCotada.aplicar(pedido, fornecedorCotacao.getCondicoesPagamento(), fornecedorCotacao.getPrazoEntrega());

        for (FornecedorCotacaoItem item : fornecedorCotacao.getItens()) {
            pedido.getItens().add(PedidoCompraItem.builder()
                    .pedido(pedido)
                    .produtoId(item.getProdutoId())
                    .quantidade(item.getQuantidade())
                    .valorUnitario(item.getValorUnitario())
                    .taxaDesconto(item.getTaxaDesconto())
                    .valorDesconto(item.getValorDesconto())
                    .valorTotal(item.getValorTotal())
                    .build());
        }
        recalcularTotais(pedido);
        pedido = repository.save(pedido);

        cotacaoCompraService.finalizar(cotacaoId);
        requisicaoCompraService.marcarPedidoGerado(cotacao.getRequisicao().getId(), request.empresaId());
        return mapper.toResponse(pedido);
    }

    public PedidoCompraItemResponse adicionarItem(Long pedidoId, PedidoCompraItemRequest request) {
        cadastroClient.buscarProduto(request.produtoId()); // fora da transação: não retém conexão
        cadastroClient.exigirProdutosAtivos(List.of(request.produtoId()));
        return new TransactionTemplate(transactionManager).execute(status -> gravarItem(pedidoId, request));
    }

    private PedidoCompraItemResponse gravarItem(Long pedidoId, PedidoCompraItemRequest request) {
        PedidoCompra pedido = buscarEntidadeParaAtualizar(pedidoId);
        exigirSituacao(pedido, SituacaoPedidoCompra.RASCUNHO, ComprasErrorCode.PEDIDO_ITEM_APENAS_EM_RASCUNHO);

        BigDecimal subtotalItem = request.quantidade().multiply(request.valorUnitario());
        BigDecimal descontoItem = calcularValorDesconto(subtotalItem, request.taxaDesconto());

        PedidoCompraItem item = PedidoCompraItem.builder()
                .pedido(pedido)
                .produtoId(request.produtoId())
                .unidadeCompraId(request.unidadeCompraId())
                .fatorConversaoEstoque(request.fatorConversaoEstoque() != null ? request.fatorConversaoEstoque() : BigDecimal.ONE)
                .quantidade(request.quantidade())
                .valorUnitario(request.valorUnitario())
                .taxaDesconto(request.taxaDesconto())
                .valorDesconto(descontoItem)
                .valorTotal(subtotalItem.subtract(descontoItem))
                .build();
        // itemRepository.save(...) explícito, não só cascade+dirty-checking — achado
        // real ao validar o vendas-service ao vivo (Fase 7, mesmo formato de código):
        // com GenerationType.IDENTITY (BaseEntity), o id só é atribuído no INSERT de
        // verdade, que só acontece no flush (fim da transação) quando o pai já é uma
        // entidade gerenciada — sem save explícito, a resposta deste POST viria com
        // item.id=null (o dado grava certo, só a resposta imediata vinha errada).
        item = itemRepository.save(item);
        pedido.getItens().add(item);
        recalcularTotais(pedido);
        return mapper.toResponse(item);
    }

    @Transactional
    public void removerItem(Long pedidoId, Long itemId) {
        PedidoCompra pedido = buscarEntidadeParaAtualizar(pedidoId);
        exigirSituacao(pedido, SituacaoPedidoCompra.RASCUNHO, ComprasErrorCode.PEDIDO_ITEM_APENAS_EM_RASCUNHO);
        PedidoCompraItem item = buscarItemEntidade(pedidoId, itemId);
        pedido.getItens().remove(item);
        recalcularTotais(pedido);
    }

    @Transactional
    public PedidoCompraResponse enviar(Long id) {
        PedidoCompra pedido = buscarEntidadeParaAtualizar(id);
        exigirSituacao(pedido, SituacaoPedidoCompra.RASCUNHO, ComprasErrorCode.PEDIDO_SITUACAO_INVALIDA);
        if (pedido.getItens().isEmpty()) {
            throw new BusinessException(ComprasErrorCode.PEDIDO_SEM_ITENS);
        }

        BigDecimal limite = configuracaoService.limiteAprovacaoDaEmpresa(pedido.getEmpresaId());
        boolean exigeAprovacao = (limite != null && pedido.getValorTotal().compareTo(limite) > 0)
                || exigeDuplaAprovacao(pedido);
        pedido.setSituacao(exigeAprovacao ? SituacaoPedidoCompra.AGUARDANDO_APROVACAO : SituacaoPedidoCompra.ENVIADO);
        return mapper.toResponse(pedido);
    }

    @Transactional
    public PedidoCompraResponse aprovar(Long id, Long aprovadorId) {
        PedidoCompra pedido = buscarEntidadeParaAtualizar(id);
        exigirSituacao(pedido, SituacaoPedidoCompra.AGUARDANDO_APROVACAO, ComprasErrorCode.PEDIDO_SITUACAO_INVALIDA);
        if (exigeDuplaAprovacao(pedido)) {
            if (aprovadorId == null || aprovadorId.equals(pedido.getPrimeiroAprovadorId())) {
                throw new ConflictException(ComprasErrorCode.PEDIDO_EXIGE_OUTRO_APROVADOR);
            }
            if (pedido.getPrimeiroAprovadorId() == null) {
                pedido.setPrimeiroAprovadorId(aprovadorId);
                return mapper.toResponse(pedido);
            }
        }
        pedido.setAprovadorId(aprovadorId);
        pedido.setDataAprovacao(Instant.now());
        pedido.setSituacao(SituacaoPedidoCompra.ENVIADO);
        return mapper.toResponse(pedido);
    }

    private boolean exigeDuplaAprovacao(PedidoCompra pedido) {
        BigDecimal limite = configuracaoService.limiteDuplaAprovacaoDaEmpresa(pedido.getEmpresaId());
        return limite != null && pedido.getValorTotal().compareTo(limite) > 0;
    }

    @Transactional
    public PedidoCompraResponse cancelar(Long id) {
        PedidoCompra pedido = buscarEntidadeParaAtualizar(id);
        boolean jaRecebeuAlgo = pedido.getSituacao() == SituacaoPedidoCompra.PARCIALMENTE_RECEBIDO
                || pedido.getSituacao() == SituacaoPedidoCompra.RECEBIDO_TOTAL;
        if (jaRecebeuAlgo || pedido.getSituacao() == SituacaoPedidoCompra.CANCELADO) {
            throw new ConflictException(ComprasErrorCode.PEDIDO_SITUACAO_INVALIDA);
        }
        descartarRecebimentoPendente(pedido);
        pedido.setSituacao(SituacaoPedidoCompra.CANCELADO);
        return mapper.toResponse(pedido);
    }

    /**
     * Encerra o que o fornecedor não vai entregar: o pedido sai das pendências e o que chegou vira conta a
     * pagar (proporcional, com frete e despesas). Pedido recebido por XML já tem as contas das duplicatas.
     */
    public PedidoCompraResponse encerrarSaldo(Long id, String motivo) {
        TransactionTemplate transacao = new TransactionTemplate(transactionManager);
        Encerramento encerramento = transacao.execute(status -> iniciarEncerramento(id));
        boolean gerarTitulos = encerramento.valorAPagar().signum() > 0;
        try {
            if (gerarTitulos) {
                // sem transação; repetir devolve os títulos ativos
                gerarContasPagar(encerramento.pedido(), encerramento.valorAPagar());
            }
            return transacao.execute(status -> concluirEncerramento(id, motivo, encerramento));
        } catch (RuntimeException falha) {
            // sem resposta, os títulos podem ter sido gerados
            if (gerarTitulos) {
                try {
                    financeiroClient.estornarContasDeCompra(id);
                } catch (RuntimeException falhaAoEstornar) {
                    falha.addSuppressed(falhaAoEstornar);
                }
            }
            try {
                transacao.executeWithoutResult(status -> liberarMarca(id, encerramento.inicio()));
            } catch (RuntimeException falhaAoLiberar) {
                falha.addSuppressed(falhaAoLiberar); // a marca expira sozinha
            }
            throw falha;
        }
    }

    private record Encerramento(PedidoCompra pedido, Instant inicio, BigDecimal valorAPagar) {
    }

    private Encerramento iniciarEncerramento(Long id) {
        PedidoCompra pedido = buscarEntidadeParaAtualizar(id);
        exigirSituacao(pedido, SituacaoPedidoCompra.PARCIALMENTE_RECEBIDO, ComprasErrorCode.PEDIDO_SITUACAO_INVALIDA);
        boolean porNfe = importacaoRepository.existsByPedidoIdAndSituacao(id, SituacaoImportacaoNfe.CONFIRMADA);
        BigDecimal valor = porNfe ? BigDecimal.ZERO : valorRecebido(pedido);
        return new Encerramento(pedido, marcarEmProcessamento(pedido), valor);
    }

    private PedidoCompraResponse concluirEncerramento(Long id, String motivo, Encerramento encerramento) {
        PedidoCompra pedido = buscarEntidadeParaAtualizar(id);
        exigirMarca(pedido, encerramento.inicio());
        pedido.setRecebimentoIniciadoEm(null);
        pedido.setSituacao(SituacaoPedidoCompra.RECEBIDO_TOTAL);
        pedido.setSaldoEncerradoEm(Instant.now());
        pedido.setSaldoEncerradoMotivo(motivo.trim());
        if (encerramento.valorAPagar().signum() > 0) {
            eventPublisher.publishEvent(new ContabilizacaoSolicitadaEvent(pedido.getEmpresaId(), "COMPRA_RECEBIDA",
                    pedido.getId(), encerramento.valorAPagar(), LocalDate.now(), "Pedido #" + pedido.getId()));
        }
        return mapper.toResponse(pedido);
    }

    private BigDecimal valorRecebido(PedidoCompra pedido) {
        BigDecimal pedidoLiquido = BigDecimal.ZERO;
        BigDecimal recebidoLiquido = BigDecimal.ZERO;
        for (PedidoCompraItem item : pedido.getItens()) {
            pedidoLiquido = pedidoLiquido.add(item.getValorTotal());
            recebidoLiquido = recebidoLiquido.add(item.getValorTotal().multiply(item.getQuantidadeRecebida())
                    .divide(item.getQuantidade(), 6, RoundingMode.HALF_UP));
        }
        return pedidoLiquido.signum() == 0 ? BigDecimal.ZERO
                : pedido.getValorTotal().multiply(recebidoLiquido).divide(pedidoLiquido, 2, RoundingMode.HALF_UP);
    }

    /**
     * Chamado pelo {@code RecebimentoCompraService} depois de gravar um recebimento —
     * recalcula se o pedido virou RECEBIDO_TOTAL ou continua PARCIALMENTE_RECEBIDO (só
     * mutação LOCAL, sem chamada cross-serviço — ver Javadoc da classe pro porquê disso
     * ter mudado). Devolve {@code true} só na transição pra RECEBIDO_TOTAL a primeira vez
     * (situação anterior != RECEBIDO_TOTAL) — o chamador usa esse booleano pra decidir se
     * inclui o passo "gerar-contas-a-pagar" na saga orquestrada
     * ({@code common.saga.SagaOrchestrator}, ver {@code RecebimentoCompraService#registrar}).
     * <p>
     * <b>Achado de refatoração (2026-09-13, piloto de Saga aplicado aqui)</b>: antes, este
     * método chamava {@link #gerarContasPagar} direto — mas isso deixava a chamada
     * cross-serviço FORA de qualquer mecanismo de compensação, o mesmo gap que motivou o
     * piloto de saga em {@code vendas-service.confirmar}. Agora {@link #gerarContasPagar}
     * só é chamado pelo passo da saga (executado no momento certo, com compensação real
     * via {@code FinanceiroClient#estornarContasDeCompra} se um passo futuro vier depois
     * dele e falhar).
     */
    @Transactional
    public boolean verificarTransicaoParaRecebidoTotal(Long pedidoId) {
        PedidoCompra pedido = buscarEntidade(pedidoId);
        boolean tudoRecebido = pedido.getItens().stream()
                .allMatch(item -> item.getQuantidadeRecebida().compareTo(item.getQuantidade()) >= 0);
        boolean transicaoParaRecebidoTotal = tudoRecebido && pedido.getSituacao() != SituacaoPedidoCompra.RECEBIDO_TOTAL;
        pedido.setSituacao(tudoRecebido ? SituacaoPedidoCompra.RECEBIDO_TOTAL : SituacaoPedidoCompra.PARCIALMENTE_RECEBIDO);
        return transicaoParaRecebidoTotal;
    }

    /**
     * Gera 1 {@code ContaPagar} por parcela no {@code financeiro-service} — fecha o gap
     * registrado desde a criação daquele módulo ("{@code ContaPagar} só {@code MANUAL}").
     * Usa {@code quantidadeParcelas}/{@code diaPrimeiroVencimento}/
     * {@code intervaloEntreParcelas}/{@code diaFixoParcela} do próprio pedido quando
     * informados (ver {@link #calcularVencimentoParcela}); sem eles, gera 1 parcela única.
     * Valor dividido IGUALMENTE entre as parcelas (última absorve o resto da divisão) —
     * mesmo critério já usado em {@code vendas-service.VendaService#gerarContasReceber},
     * mesmo motivo (sem um campo de peso de distribuição confiável por parcela).
     */
    void gerarContasPagar(PedidoCompra pedido) {
        gerarContasPagar(pedido, pedido.getValorTotal());
    }

    private void gerarContasPagar(PedidoCompra pedido, BigDecimal total) {
        LocalDate dataBase = pedido.getDataPedido() != null ? pedido.getDataPedido() : LocalDate.now();
        int quantidade = pedido.getQuantidadeParcelas() != null && pedido.getQuantidadeParcelas() > 0
                ? pedido.getQuantidadeParcelas() : 1;

        BigDecimal valorParcela = total.divide(BigDecimal.valueOf(quantidade), 2, RoundingMode.DOWN); // centavos; a última leva a sobra
        BigDecimal somaParcelas = valorParcela.multiply(BigDecimal.valueOf(quantidade));
        BigDecimal ajusteUltimaParcela = total.subtract(somaParcelas);

        List<ParcelaFinanceiroClientRequest> parcelas = new ArrayList<>();
        for (int i = 1; i <= quantidade; i++) {
            BigDecimal valor = (i == quantidade) ? valorParcela.add(ajusteUltimaParcela) : valorParcela;
            parcelas.add(new ParcelaFinanceiroClientRequest(i, calcularVencimentoParcela(pedido, dataBase, i), valor));
        }

        financeiroClient.gerarContasPagar(new GerarContasPagarClientRequest(
                pedido.getId(), pedido.getEmpresaId(), pedido.getFornecedorId(), dataBase, parcelas));
    }

    /**
     * Sem {@code quantidadeParcelas} informado: parcela única, vencimento em
     * {@code dataPrevisaoPagamento} quando existir, senão {@code dataBase + 30 dias}.
     * Com parcelamento: {@code dataBase + diaPrimeiroVencimento + (n-1)*intervaloEntreParcelas}
     * dias (defaults 30/30 quando não informados), com {@code diaFixoParcela} ajustando o
     * dia-do-mês do resultado quando presente (clamped ao último dia do mês, pra meses
     * mais curtos que o dia fixo configurado).
     */
    private LocalDate calcularVencimentoParcela(PedidoCompra pedido, LocalDate dataBase, int numeroParcela) {
        if (pedido.getQuantidadeParcelas() == null || pedido.getQuantidadeParcelas() <= 0) {
            return pedido.getDataPrevisaoPagamento() != null ? pedido.getDataPrevisaoPagamento() : dataBase.plusDays(30);
        }
        int diaPrimeiroVencimento = pedido.getDiaPrimeiroVencimento() != null ? pedido.getDiaPrimeiroVencimento() : 30;
        int intervalo = pedido.getIntervaloEntreParcelas() != null ? pedido.getIntervaloEntreParcelas() : 30;
        LocalDate vencimento = dataBase.plusDays(diaPrimeiroVencimento + (long) (numeroParcela - 1) * intervalo);
        if (pedido.getDiaFixoParcela() != null) {
            int diaFixo = Math.min(pedido.getDiaFixoParcela(), vencimento.lengthOfMonth());
            vencimento = vencimento.withDayOfMonth(diaFixo);
        }
        return vencimento;
    }

    private void marcarOrigemComoPedidoGerada(OrigemPedidoCompra origemTipo, Long origemId, Long empresaId) {
        if (origemId == null) {
            return;
        }
        switch (origemTipo) {
            case REQUISICAO -> requisicaoCompraService.marcarPedidoGerado(origemId, empresaId);
            case COTACAO -> requisicaoCompraService.marcarPedidoGerado(
                    cotacaoCompraService.buscarEntidade(origemId).getRequisicao().getId(), empresaId);
            case AVULSO -> { /* sem origem a marcar */ }
        }
    }

    private void recalcularTotais(PedidoCompra pedido) {
        BigDecimal subtotal = BigDecimal.ZERO;
        BigDecimal desconto = BigDecimal.ZERO;
        for (PedidoCompraItem item : pedido.getItens()) {
            subtotal = subtotal.add(item.getQuantidade().multiply(item.getValorUnitario()));
            desconto = desconto.add(item.getValorDesconto());
        }
        BigDecimal frete = coalesce(pedido.getValorFrete());
        BigDecimal seguro = coalesce(pedido.getValorSeguro());
        BigDecimal outrasDespesas = coalesce(pedido.getValorOutrasDespesas());

        pedido.setValorSubtotal(subtotal);
        pedido.setValorDesconto(desconto);
        pedido.setValorTotal(subtotal.subtract(desconto).add(frete).add(seguro).add(outrasDespesas));
    }

    private BigDecimal coalesce(BigDecimal valor) {
        return valor != null ? valor : BigDecimal.ZERO;
    }

    private BigDecimal calcularValorDesconto(BigDecimal valorSubtotal, BigDecimal taxaDesconto) {
        if (taxaDesconto == null || taxaDesconto.signum() == 0) {
            return BigDecimal.ZERO;
        }
        return valorSubtotal.multiply(taxaDesconto).divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP);
    }

    private void exigirSituacao(PedidoCompra pedido, SituacaoPedidoCompra esperada, ComprasErrorCode erro) {
        if (pedido.getSituacao() != esperada) {
            throw new ConflictException(erro);
        }
    }

    /**
     * Com o pedido travado: recusa se há recebimento em processamento; o que ficou abandonado (processo caiu no meio)
     * é apagado. Os movimentos já feitos por ele não se repetem, pela chave de idempotência.
     */
    void descartarRecebimentoPendente(PedidoCompra pedido) {
        if (emProcessamento(pedido.getRecebimentoIniciadoEm())) {
            throw new ConflictException(ComprasErrorCode.RECEBIMENTO_EM_ANDAMENTO);
        }
        if (pedido.getRecebimentoPendenteId() != null) {
            recebimentoRepository.findById(pedido.getRecebimentoPendenteId()).ifPresent(recebimentoRepository::delete);
            recebimentoRepository.flush();
        }
        pedido.setRecebimentoIniciadoEm(null);
        pedido.setRecebimentoPendenteId(null);
    }

    /** Marca (com o pedido travado) uma operação cujas chamadas remotas correm fora da transação. */
    Instant marcarEmProcessamento(PedidoCompra pedido) {
        descartarRecebimentoPendente(pedido);
        Instant inicio = Instant.now().truncatedTo(ChronoUnit.MICROS);
        pedido.setRecebimentoIniciadoEm(inicio);
        return inicio;
    }

    void exigirMarca(PedidoCompra pedido, Instant inicio) {
        if (!inicio.equals(pedido.getRecebimentoIniciadoEm())) {
            throw new ConflictException(ComprasErrorCode.RECEBIMENTO_EM_ANDAMENTO);
        }
    }

    void liberarMarca(Long pedidoId, Instant inicio) {
        PedidoCompra pedido = buscarEntidadeParaAtualizar(pedidoId);
        if (inicio.equals(pedido.getRecebimentoIniciadoEm())) {
            pedido.setRecebimentoIniciadoEm(null);
        }
    }

    static boolean emProcessamento(Instant inicio) {
        return inicio != null && inicio.isAfter(Instant.now().minus(VALIDADE_RECEBIMENTO));
    }

    PedidoCompraItem buscarItemEntidade(Long pedidoId, Long itemId) {
        return itemRepository.findById(itemId)
                .filter(candidato -> candidato.getPedido().getId().equals(pedidoId))
                .orElseThrow(() -> NotFoundException.of("Item de pedido de compra", itemId));
    }

    /** Como {@link #buscarEntidade}, mas com {@code FOR UPDATE} — para operações que alteram a quantidade recebida. */
    PedidoCompra buscarEntidadeParaAtualizar(Long id) {
        return repository.buscarParaAtualizar(id).orElseThrow(() -> NotFoundException.of("Pedido de compra", id));
    }

    PedidoCompra buscarEntidade(Long id) {
        return repository.findById(id).orElseThrow(() -> NotFoundException.of("Pedido de compra", id));
    }
}
