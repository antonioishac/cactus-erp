package br.com.cactusdigital.erp.compras.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.common.saga.SagaOrchestrator;
import br.com.cactusdigital.erp.common.saga.SagaStep;
import br.com.cactusdigital.erp.compras.client.CadastroClient;
import br.com.cactusdigital.erp.compras.client.EstoqueClient;
import br.com.cactusdigital.erp.compras.client.EstoqueMovimentoClientRequest;
import br.com.cactusdigital.erp.compras.client.FinanceiroClient;
import br.com.cactusdigital.erp.compras.client.FiscalClient;
import br.com.cactusdigital.erp.compras.client.GerarContasPagarNfeClientRequest;
import br.com.cactusdigital.erp.compras.client.ParcelaFinanceiroClientRequest;
import br.com.cactusdigital.erp.compras.dto.ConfirmarImportacaoNfeRequest;
import br.com.cactusdigital.erp.compras.dto.ImportacaoNfeResponse;
import br.com.cactusdigital.erp.compras.entity.DeParaFornecedorProduto;
import br.com.cactusdigital.erp.compras.entity.ImportacaoNfe;
import br.com.cactusdigital.erp.compras.entity.ImportacaoNfeItem;
import br.com.cactusdigital.erp.compras.entity.ImportacaoNfeLote;
import br.com.cactusdigital.erp.compras.entity.PedidoCompra;
import br.com.cactusdigital.erp.compras.entity.PedidoCompraItem;
import br.com.cactusdigital.erp.compras.entity.RecebimentoCompra;
import br.com.cactusdigital.erp.compras.entity.RecebimentoCompraItem;
import br.com.cactusdigital.erp.compras.entity.SituacaoImportacaoNfe;
import br.com.cactusdigital.erp.compras.entity.SituacaoPedidoCompra;
import br.com.cactusdigital.erp.compras.event.ContabilizacaoSolicitadaEvent;
import br.com.cactusdigital.erp.compras.event.EstornoContabilSolicitadoEvent;
import br.com.cactusdigital.erp.compras.event.PrecoCompraAtualizadoEvent;
import br.com.cactusdigital.erp.compras.exception.ComprasErrorCode;
import br.com.cactusdigital.erp.compras.repository.DeParaFornecedorProdutoRepository;
import br.com.cactusdigital.erp.compras.repository.ImportacaoNfeRepository;
import br.com.cactusdigital.erp.compras.repository.PedidoCompraRepository;
import br.com.cactusdigital.erp.compras.repository.RecebimentoCompraItemRepository;
import br.com.cactusdigital.erp.compras.repository.RecebimentoCompraRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Confirma (e estorna) a entrada de uma NF-e conferida. As chamadas remotas correm fora de transação; estoque e
 * financeiro são passos de saga, compensados se um deles ou a gravação final falhar.
 */
@Service
@RequiredArgsConstructor
public class EntradaNfeService {

    /** Separa a chave de contabilização das entradas por NF-e da chave dos pedidos (mesmo evento). */
    private static final long BASE_CONTABIL = 1_000_000_000_000L;

    private final CadastroClient cadastroClient;
    private final ImportacaoNfeRepository repository;
    private final DeParaFornecedorProdutoRepository deParaRepository;
    private final PedidoCompraRepository pedidoRepository;
    private final PedidoCompraService pedidoCompraService;
    private final RecebimentoCompraRepository recebimentoRepository;
    private final RecebimentoCompraItemRepository recebimentoItemRepository;
    private final EstoqueClient estoqueClient;
    private final FinanceiroClient financeiroClient;
    private final FiscalClient fiscalClient;
    private final ConferenciaNfe conferencia;
    private final SagaOrchestrator sagaOrchestrator;
    private final SagaAuditoriaService sagaAuditoriaService;
    private final ApplicationEventPublisher eventPublisher;
    private final PlatformTransactionManager transactionManager;

    /** Uma movimentação de estoque (o item inteiro, ou a parte dele em um lote), já fora da transação. */
    private record Entrada(String nome, Long produtoId, Long depositoId, Long loteRegistroId, String codigoLote,
            LocalDate fabricacao, LocalDate validade, Long loteId, BigDecimal quantidade, BigDecimal custo,
            String chave, String chaveEstorno) {
    }

    private record Previa(Long empresaId, String chaveAcesso, Map<Long, Long> depositoPorItem, List<Long> produtoIds) {
    }

    private record Preparo(ImportacaoNfe importacao, Instant inicio, Instant inicioPedido, int tentativa,
            List<Entrada> entradas, List<ParcelaFinanceiroClientRequest> parcelas) {
    }

    /**
     * Três tempos: transação curta que valida, grava depósitos e custos e marca a importação (e o pedido); saga sem
     * transação; transação curta que confirma. As chaves de idempotência dependem do conteúdo da entrada.
     */
    public ImportacaoNfeResponse confirmar(Long id, ConfirmarImportacaoNfeRequest request, Long usuarioId) {
        TransactionTemplate transacao = new TransactionTemplate(transactionManager);
        Previa previa = transacao.execute(status -> previa(id, request));
        // consultas remotas sem transação: não retêm conexão
        ImportacaoNfeService.exigirNaoCancelada(
                fiscalClient.situacaoPorChave(previa.empresaId(), previa.chaveAcesso()).orElse(null));
        validarDepositos(previa);
        Map<Long, CadastroClient.Produto> produtos = previa.produtoIds().stream()
                .collect(Collectors.toMap(p -> p, cadastroClient::buscarProduto));

        Preparo preparo = transacao.execute(status -> iniciarEntrada(id, request, previa, produtos));
        Map<Long, Long> lotes = new HashMap<>();
        AtomicReference<ImportacaoNfeResponse> resposta = new AtomicReference<>();
        try {
            List<SagaStep<ImportacaoNfe>> passos = passosDeEntrada(preparo, lotes);
            passos.add(passo("concluir-entrada",
                    () -> resposta.set(transacao.execute(
                            status -> concluirEntrada(id, request, usuarioId, preparo, lotes))),
                    () -> { }));
            sagaOrchestrator.executar("ENTRADA_NFE", preparo.importacao(), passos,
                    new CompraSagaAuditor<>(sagaAuditoriaService, "IMPORTACAO_NFE"));
        } catch (RuntimeException falha) {
            liberar(transacao, id, preparo, falha);
            throw falha;
        }
        return resposta.get();
    }

    public ImportacaoNfeResponse estornar(Long id) {
        TransactionTemplate transacao = new TransactionTemplate(transactionManager);
        Preparo preparo = transacao.execute(status -> iniciarEstorno(id));
        AtomicReference<ImportacaoNfeResponse> resposta = new AtomicReference<>();
        try {
            List<SagaStep<ImportacaoNfe>> passos = new ArrayList<>();
            for (Entrada entrada : preparo.entradas()) {
                Runnable repor = () -> estoqueClient.registrarEntrada(
                        entrada(preparo, entrada, entrada.loteId(), true));
                passos.add(passo("estornar-" + entrada.nome(), () -> desfazendoSeFalhar(
                        () -> estoqueClient.registrarSaida(saida(preparo, entrada, entrada.loteId(), false)), repor),
                        repor));
            }
            // por último entre os remotos: o financeiro recusa se houver parcela paga, e então o estoque volta
            passos.add(passo("cancelar-contas-a-pagar", () -> financeiroClient.estornarContasDeNfe(id), () -> { }));
            passos.add(passo("concluir-estorno",
                    () -> resposta.set(transacao.execute(status -> concluirEstorno(id, preparo))), () -> { }));
            sagaOrchestrator.executar("ESTORNO_NFE", preparo.importacao(), passos,
                    new CompraSagaAuditor<>(sagaAuditoriaService, "IMPORTACAO_NFE"));
        } catch (RuntimeException falha) {
            liberar(transacao, id, preparo, falha);
            throw falha;
        }
        return resposta.get();
    }

    private Previa previa(Long id, ConfirmarImportacaoNfeRequest request) {
        ImportacaoNfe importacao = buscarNaSituacao(id, SituacaoImportacaoNfe.PENDENTE);
        validar(importacao);
        return new Previa(importacao.getEmpresaId(), importacao.getChaveAcesso(), depositos(importacao, request),
                importacao.getItens().stream().map(ImportacaoNfeItem::getProdutoId).distinct().toList());
    }

    private Preparo iniciarEntrada(Long id, ConfirmarImportacaoNfeRequest request, Previa previa,
            Map<Long, CadastroClient.Produto> produtos) {
        ImportacaoNfe importacao = buscarNaSituacao(id, SituacaoImportacaoNfe.PENDENTE);
        validar(importacao);
        Map<Long, Long> depositos = depositos(importacao, request);
        // alguém alterou a conferência depois das consultas: o usuário confirma de novo
        if (!depositos.equals(previa.depositoPorItem())
                || importacao.getItens().stream().anyMatch(i -> !produtos.containsKey(i.getProdutoId()))) {
            throw new ConflictException(ComprasErrorCode.NFE_SITUACAO_INVALIDA);
        }
        exigirLotes(importacao, produtos);
        importacao.getItens().forEach(i -> i.setDepositoId(depositos.get(i.getId())));
        calcular(importacao, !Boolean.FALSE.equals(request.incluirIpiNoCusto()),
                !Boolean.FALSE.equals(request.incluirStNoCusto()));
        List<ParcelaFinanceiroClientRequest> parcelas = parcelas(importacao, request);

        Instant inicioPedido = null;
        if (importacao.getPedidoId() != null) {
            PedidoCompra pedido = pedidoCompraService.buscarEntidadeParaAtualizar(importacao.getPedidoId());
            inicioPedido = pedidoCompraService.marcarEmProcessamento(pedido);
            conferencia.exigirCompativel(importacao, pedido);
            if (!conferencia.divergencias(importacao).isEmpty()
                    && !Boolean.TRUE.equals(request.aceitarDivergencias())) {
                throw new BusinessException(ComprasErrorCode.NFE_DIVERGENCIA_NAO_ACEITA);
            }
        }
        Instant inicio = Instant.now().truncatedTo(ChronoUnit.MICROS);
        importacao.setProcessandoDesde(inicio);
        int tentativa = importacao.getTentativa() + 1;
        return new Preparo(importacao, inicio, inicioPedido, tentativa, entradas(importacao, tentativa), parcelas);
    }

    private ImportacaoNfeResponse concluirEntrada(Long id, ConfirmarImportacaoNfeRequest request, Long usuarioId,
            Preparo preparo, Map<Long, Long> lotes) {
        ImportacaoNfe importacao = buscarMarcada(id, preparo.inicio());
        if (recebimentoRepository.existsByChaveAcessoNfe(importacao.getChaveAcesso())) {
            throw new ConflictException(ComprasErrorCode.NFE_JA_IMPORTADA);
        }
        importacao.setSituacao(SituacaoImportacaoNfe.CONFIRMADA);
        importacao.setTentativa(preparo.tentativa());
        importacao.setUsuarioId(usuarioId);
        importacao.setDataConfirmacao(Instant.now());
        importacao.setProcessandoDesde(null);
        importacao.getItens().forEach(i -> i.getLotes()
                .forEach(l -> l.setLoteId(lotes.getOrDefault(l.getId(), l.getLoteId()))));
        if (importacao.getPedidoId() != null) {
            receberNoPedido(importacao, request, usuarioId, preparo.inicioPedido());
        }
        lembrarDePara(importacao);
        repository.flush();

        // entregues só depois do commit
        eventPublisher.publishEvent(new ContabilizacaoSolicitadaEvent(importacao.getEmpresaId(), "COMPRA_RECEBIDA",
                chaveContabil(importacao), importacao.getValorTotal(), request.dataRecebimento(),
                "NF " + importacao.getNumero()));
        if (!Boolean.FALSE.equals(request.atualizarPrecoCompra())) {
            publicarPrecos(importacao);
        }
        return conferencia.montar(importacao);
    }

    private Preparo iniciarEstorno(Long id) {
        ImportacaoNfe importacao = buscarNaSituacao(id, SituacaoImportacaoNfe.CONFIRMADA);
        Instant inicioPedido = importacao.getRecebimentoId() == null ? null : pedidoCompraService.marcarEmProcessamento(
                pedidoCompraService.buscarEntidadeParaAtualizar(importacao.getPedidoId()));
        Instant inicio = Instant.now().truncatedTo(ChronoUnit.MICROS);
        importacao.setProcessandoDesde(inicio);
        return new Preparo(importacao, inicio, inicioPedido, importacao.getTentativa(),
                entradas(importacao, importacao.getTentativa()), List.of());
    }

    private ImportacaoNfeResponse concluirEstorno(Long id, Preparo preparo) {
        ImportacaoNfe importacao = buscarMarcada(id, preparo.inicio());
        Long chaveContabil = chaveContabil(importacao);
        if (importacao.getRecebimentoId() != null) {
            desfazerRecebimento(importacao, preparo.inicioPedido());
        }
        importacao.setSituacao(SituacaoImportacaoNfe.ESTORNADA);
        importacao.setProcessandoDesde(null);
        repository.flush();
        eventPublisher.publishEvent(new EstornoContabilSolicitadoEvent(importacao.getEmpresaId(), "COMPRA_RECEBIDA",
                chaveContabil, "Estorno da entrada da NF " + importacao.getNumero()));
        return conferencia.montar(importacao);
    }

    private ImportacaoNfe buscarMarcada(Long id, Instant inicio) {
        ImportacaoNfe importacao = repository.buscarParaAtualizar(id)
                .orElseThrow(() -> NotFoundException.of("Importação de NF-e", id));
        if (!inicio.equals(importacao.getProcessandoDesde())) {
            throw new ConflictException(ComprasErrorCode.NFE_SITUACAO_INVALIDA);
        }
        return importacao;
    }

    private void liberar(TransactionTemplate transacao, Long id, Preparo preparo, RuntimeException falha) {
        try {
            transacao.executeWithoutResult(status -> {
                ImportacaoNfe importacao = repository.buscarParaAtualizar(id).orElseThrow();
                if (preparo.inicio().equals(importacao.getProcessandoDesde())) {
                    importacao.setProcessandoDesde(null);
                }
                if (preparo.inicioPedido() != null) {
                    pedidoCompraService.liberarMarca(importacao.getPedidoId(), preparo.inicioPedido());
                }
            });
        } catch (RuntimeException falhaAoLiberar) {
            falha.addSuppressed(falhaAoLiberar); // as marcas expiram sozinhas
        }
    }

    private void validar(ImportacaoNfe importacao) {
        if (importacao.getFornecedorId() == null) {
            throw new BusinessException(ComprasErrorCode.NFE_FORNECEDOR_NAO_CADASTRADO);
        }
        if (importacao.getItens().stream().anyMatch(i -> i.getProdutoId() == null)) {
            throw new BusinessException(ComprasErrorCode.NFE_ITEM_SEM_VINCULO);
        }
        if (recebimentoRepository.existsByChaveAcessoNfe(importacao.getChaveAcesso())) {
            throw new ConflictException(ComprasErrorCode.NFE_JA_IMPORTADA);
        }
    }

    private static Map<Long, Long> depositos(ImportacaoNfe importacao, ConfirmarImportacaoNfeRequest request) {
        Map<Long, Long> porItem = request.itens() == null ? Map.of() : request.itens().stream().collect(
                Collectors.toMap(ConfirmarImportacaoNfeRequest.ItemDeposito::itemId,
                        ConfirmarImportacaoNfeRequest.ItemDeposito::depositoId, (a, b) -> b));
        Map<Long, Long> depositos = new HashMap<>();
        importacao.getItens().forEach(i -> depositos.put(i.getId(), porItem.getOrDefault(i.getId(), request.depositoId())));
        return depositos;
    }

    private void validarDepositos(Previa previa) {
        for (Long depositoId : previa.depositoPorItem().values().stream().distinct().toList()) {
            var deposito = estoqueClient.buscarDeposito(depositoId);
            if (deposito == null || !previa.empresaId().equals(deposito.empresaId())) {
                throw new BusinessException(ComprasErrorCode.NFE_DEPOSITO_INVALIDO);
            }
        }
    }

    /** Produto com controle de lote/validade não entra sem lote: o do rastro do XML ou o digitado na conferência. */
    private static void exigirLotes(ImportacaoNfe importacao, Map<Long, CadastroClient.Produto> produtos) {
        for (ImportacaoNfeItem item : importacao.getItens()) {
            var produto = produtos.get(item.getProdutoId());
            boolean validade = Boolean.TRUE.equals(produto.controlaValidade());
            if (!validade && !Boolean.TRUE.equals(produto.controlaLote())) {
                continue;
            }
            if (item.getLotes().isEmpty()
                    || (validade && item.getLotes().stream().anyMatch(l -> l.getDataValidade() == null))) {
                throw new BusinessException(ComprasErrorCode.NFE_LOTE_OBRIGATORIO, "Item " + item.getNumeroItem()
                        + ": informe o lote" + (validade ? " e a validade" : "") + " antes de confirmar");
            }
        }
    }

    /** Quantidade em unidade de estoque e custo; o rastro divide o item proporcionalmente, o último lote absorve o resto. */
    private void calcular(ImportacaoNfe importacao, boolean comIpi, boolean comSt) {
        for (ImportacaoNfeItem item : importacao.getItens()) {
            BigDecimal quantidade = ConferenciaNfe.quantidadeEstoque(item);
            if (quantidade.signum() <= 0) {
                throw new BusinessException(ComprasErrorCode.NFE_ITEM_SEM_VINCULO, "Quantidade convertida inválida");
            }
            item.setQuantidadeEstoque(quantidade);
            item.setCustoUnitario(ConferenciaNfe.custoUnitario(item, comIpi, comSt));
            BigDecimal totalRastro = item.getLotes().stream().map(ImportacaoNfeLote::getQuantidade)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal restante = quantidade;
            for (int i = 0; i < item.getLotes().size(); i++) {
                ImportacaoNfeLote lote = item.getLotes().get(i);
                BigDecimal parte = i == item.getLotes().size() - 1 ? restante
                        : quantidade.multiply(lote.getQuantidade()).divide(totalRastro, 6, RoundingMode.DOWN);
                lote.setQuantidadeEstoque(parte);
                restante = restante.subtract(parte);
            }
        }
    }

    private List<ParcelaFinanceiroClientRequest> parcelas(ImportacaoNfe importacao, ConfirmarImportacaoNfeRequest request) {
        if (Boolean.FALSE.equals(request.gerarContasPagar())) {
            return List.of();
        }
        List<ConfirmarImportacaoNfeRequest.Parcela> informadas = request.parcelas() != null ? request.parcelas()
                : importacao.getDuplicatas().stream()
                        .map(d -> new ConfirmarImportacaoNfeRequest.Parcela(d.getDataVencimento(), d.getValor())).toList();
        if (informadas.isEmpty()) {
            throw new BusinessException(ComprasErrorCode.NFE_SITUACAO_INVALIDA,
                    "A nota não traz duplicatas: informe as parcelas ou desmarque o contas a pagar");
        }
        List<ParcelaFinanceiroClientRequest> parcelas = new ArrayList<>();
        for (var p : informadas) {
            parcelas.add(new ParcelaFinanceiroClientRequest(parcelas.size() + 1, p.dataVencimento(), p.valor()));
        }
        return parcelas;
    }

    private void receberNoPedido(ImportacaoNfe importacao, ConfirmarImportacaoNfeRequest request, Long usuarioId,
            Instant inicioPedido) {
        PedidoCompra pedido = pedidoCompraService.buscarEntidadeParaAtualizar(importacao.getPedidoId());
        pedidoCompraService.exigirMarca(pedido, inicioPedido);
        pedido.setRecebimentoIniciadoEm(null);

        RecebimentoCompra recebimento = RecebimentoCompra.builder()
                .pedido(pedido)
                .usuarioId(usuarioId)
                .dataRecebimento(request.dataRecebimento())
                .numeroNotaFiscal(importacao.getNumero())
                .chaveAcessoNfe(importacao.getChaveAcesso())
                .observacao("Entrada pelo XML, importação #" + importacao.getId())
                .build();
        for (ImportacaoNfeItem item : importacao.getItens()) {
            BigDecimal restante = item.getQuantidadeEstoque();
            for (PedidoCompraItem pedidoItem : pedido.getItens()) {
                if (!pedidoItem.getProdutoId().equals(item.getProdutoId()) || restante.signum() <= 0) {
                    continue;
                }
                // na unidade de compra do pedido; o excedente da nota entra no estoque mas não no pedido
                BigDecimal recebida = restante.divide(pedidoItem.getFatorConversaoEstoque(), 6, RoundingMode.HALF_UP)
                        .min(pedidoItem.getQuantidadePendente());
                if (recebida.signum() <= 0) {
                    continue;
                }
                restante = restante.subtract(recebida.multiply(pedidoItem.getFatorConversaoEstoque()));
                pedidoItem.setQuantidadeRecebida(pedidoItem.getQuantidadeRecebida().add(recebida));
                recebimento.getItens().add(RecebimentoCompraItem.builder()
                        .recebimento(recebimento)
                        .pedidoCompraItem(pedidoItem)
                        .quantidadeRecebida(recebida)
                        .depositoId(item.getDepositoId())
                        .build());
            }
        }
        if (!recebimento.getItens().isEmpty()) {
            recebimentoRepository.save(recebimento);
            recebimentoItemRepository.saveAll(recebimento.getItens());
            importacao.setRecebimentoId(recebimento.getId());
            pedidoCompraService.verificarTransicaoParaRecebidoTotal(pedido.getId());
        }
    }

    private void desfazerRecebimento(ImportacaoNfe importacao, Instant inicioPedido) {
        PedidoCompra pedido = pedidoCompraService.buscarEntidadeParaAtualizar(importacao.getPedidoId());
        pedidoCompraService.exigirMarca(pedido, inicioPedido);
        pedido.setRecebimentoIniciadoEm(null);
        RecebimentoCompra recebimento = recebimentoRepository.findById(importacao.getRecebimentoId()).orElseThrow();
        for (RecebimentoCompraItem item : recebimento.getItens()) {
            PedidoCompraItem pedidoItem = item.getPedidoCompraItem();
            pedidoItem.setQuantidadeRecebida(
                    pedidoItem.getQuantidadeRecebida().subtract(item.getQuantidadeRecebida()).max(BigDecimal.ZERO));
        }
        boolean nadaRecebido = pedido.getItens().stream().allMatch(i -> i.getQuantidadeRecebida().signum() == 0);
        pedido.setSituacao(nadaRecebido ? SituacaoPedidoCompra.ENVIADO : SituacaoPedidoCompra.PARCIALMENTE_RECEBIDO);
        importacao.setRecebimentoId(null);
        recebimentoRepository.delete(recebimento);
        pedidoRepository.flush();
    }

    private void lembrarDePara(ImportacaoNfe importacao) {
        for (ImportacaoNfeItem item : importacao.getItens()) {
            DeParaFornecedorProduto dePara = deParaRepository
                    .findByFornecedorIdAndCodigoFornecedorAndUnidadeFornecedor(
                            importacao.getFornecedorId(), item.getCodigoFornecedor(), item.getUnidade())
                    .orElseGet(() -> DeParaFornecedorProduto.builder()
                            .fornecedorId(importacao.getFornecedorId())
                            .codigoFornecedor(item.getCodigoFornecedor())
                            .unidadeFornecedor(item.getUnidade())
                            .build());
            dePara.setGtin(item.getGtin());
            dePara.setProdutoId(item.getProdutoId());
            dePara.setFatorConversao(item.getFatorConversao());
            deParaRepository.save(dePara);
        }
    }

    private static List<Entrada> entradas(ImportacaoNfe importacao, int tentativa) {
        List<Entrada> entradas = new ArrayList<>();
        for (ImportacaoNfeItem item : importacao.getItens()) {
            if (item.getLotes().isEmpty()) {
                entradas.add(novaEntrada(importacao, tentativa, item, null, item.getQuantidadeEstoque()));
            }
            for (ImportacaoNfeLote lote : item.getLotes()) {
                if (lote.getQuantidadeEstoque().signum() > 0) {
                    entradas.add(novaEntrada(importacao, tentativa, item, lote, lote.getQuantidadeEstoque()));
                }
            }
        }
        return entradas;
    }

    private static Entrada novaEntrada(ImportacaoNfe importacao, int tentativa, ImportacaoNfeItem item,
            ImportacaoNfeLote lote, BigDecimal quantidade) {
        String codigo = lote == null ? null : lote.getCodigo();
        String conteudo = String.join("|", String.valueOf(item.getNumeroItem()), String.valueOf(codigo),
                String.valueOf(item.getDepositoId()), numero(quantidade), numero(item.getCustoUnitario()));
        String sufixo = importacao.getId() + ":" + tentativa + ":"
                + UUID.nameUUIDFromBytes(conteudo.getBytes(StandardCharsets.UTF_8));
        return new Entrada("item-" + item.getNumeroItem() + (lote == null ? "" : "-lote-" + codigo),
                item.getProdutoId(), item.getDepositoId(), lote == null ? null : lote.getId(), codigo,
                lote == null ? null : lote.getDataFabricacao(), lote == null ? null : lote.getDataValidade(),
                lote == null ? null : lote.getLoteId(), quantidade, item.getCustoUnitario(),
                "NFE:" + sufixo, "ENFE:" + sufixo);
    }

    /** Na escala do banco: a chave calculada no estorno tem de bater com a da entrada. */
    private static String numero(BigDecimal valor) {
        return valor.setScale(6, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    private List<SagaStep<ImportacaoNfe>> passosDeEntrada(Preparo preparo, Map<Long, Long> lotes) {
        ImportacaoNfe importacao = preparo.importacao();
        List<SagaStep<ImportacaoNfe>> passos = new ArrayList<>();
        for (Entrada entrada : preparo.entradas()) {
            Runnable desfazer = () -> estoqueClient.registrarSaida(
                    saida(preparo, entrada, lotes.get(entrada.loteRegistroId()), true));
            passos.add(passo("entrada-" + entrada.nome(), () -> {
                if (entrada.loteRegistroId() != null) {
                    lotes.put(entrada.loteRegistroId(), estoqueClient.obterOuCriarLote(entrada.produtoId(),
                            entrada.codigoLote(), entrada.fabricacao(), entrada.validade()));
                }
                desfazendoSeFalhar(() -> estoqueClient.registrarEntrada(
                        entrada(preparo, entrada, lotes.get(entrada.loteRegistroId()), false)), desfazer);
            }, desfazer));
        }
        if (!preparo.parcelas().isEmpty()) {
            LocalDate emissao = importacao.getDataEmissao() != null ? importacao.getDataEmissao() : LocalDate.now();
            GerarContasPagarNfeClientRequest titulos = new GerarContasPagarNfeClientRequest(importacao.getId(),
                    importacao.getEmpresaId(), importacao.getFornecedorId(), emissao, importacao.getNumero(),
                    preparo.parcelas());
            Runnable cancelar = () -> financeiroClient.estornarContasDeNfe(importacao.getId());
            passos.add(passo("gerar-contas-a-pagar",
                    () -> desfazendoSeFalhar(() -> financeiroClient.gerarContasPagarDeNfe(titulos), cancelar), cancelar));
        }
        return passos;
    }

    /** O passo que falha também é desfeito: sem resposta, o efeito pode ter sido feito. */
    private static void desfazendoSeFalhar(Runnable executar, Runnable desfazer) {
        try {
            executar.run();
        } catch (RuntimeException falha) {
            try {
                desfazer.run();
            } catch (RuntimeException falhaAoDesfazer) {
                falha.addSuppressed(falhaAoDesfazer);
            }
            throw falha;
        }
    }

    private static EstoqueMovimentoClientRequest entrada(Preparo preparo, Entrada e, Long loteId, boolean compensacao) {
        return movimento(preparo.importacao(), e, loteId, "ENTRADA", "COMPRA_NFE", e.chave(), e.chaveEstorno(),
                compensacao);
    }

    private static EstoqueMovimentoClientRequest saida(Preparo preparo, Entrada e, Long loteId, boolean compensacao) {
        return movimento(preparo.importacao(), e, loteId, "SAIDA", "ESTORNO_COMPRA", e.chaveEstorno(), e.chave(),
                compensacao);
    }

    private static EstoqueMovimentoClientRequest movimento(ImportacaoNfe importacao, Entrada e, Long loteId,
            String tipo, String origem, String chave, String chaveDesfeita, boolean somenteSeAplicada) {
        return new EstoqueMovimentoClientRequest(e.produtoId(), e.depositoId(), loteId, null, tipo, null,
                e.quantidade(), e.custo(), origem, importacao.getId(), null,
                "NF " + importacao.getNumero() + " (importação #" + importacao.getId() + ")",
                chave, chaveDesfeita, somenteSeAplicada);
    }

    private static SagaStep<ImportacaoNfe> passo(String nome, Runnable executar, Runnable compensar) {
        // o nome vai para uma coluna VARCHAR(80)
        String curto = nome.length() > 80 ? nome.substring(0, 80) : nome;
        return new SagaStep<>() {
            @Override
            public String nome() {
                return curto;
            }

            @Override
            public void executar(ImportacaoNfe contexto) {
                executar.run();
            }

            @Override
            public void compensar(ImportacaoNfe contexto) {
                compensar.run();
            }
        };
    }

    private void publicarPrecos(ImportacaoNfe importacao) {
        importacao.getItens().stream()
                .collect(Collectors.toMap(ImportacaoNfeItem::getProdutoId, i -> i, (a, b) -> b))
                .values().forEach(i -> eventPublisher.publishEvent(new PrecoCompraAtualizadoEvent(i.getProdutoId(),
                        ConferenciaNfe.precoLiquido(i), i.getCustoUnitario())));
    }

    private static long chaveContabil(ImportacaoNfe importacao) {
        return BASE_CONTABIL + importacao.getId() * 100 + importacao.getTentativa();
    }

    private ImportacaoNfe buscarNaSituacao(Long id, SituacaoImportacaoNfe situacao) {
        ImportacaoNfe importacao = repository.buscarParaAtualizar(id)
                .orElseThrow(() -> NotFoundException.of("Importação de NF-e", id));
        if (importacao.getSituacao() != situacao
                || PedidoCompraService.emProcessamento(importacao.getProcessandoDesde())) {
            throw new ConflictException(ComprasErrorCode.NFE_SITUACAO_INVALIDA);
        }
        return importacao;
    }
}
