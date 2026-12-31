package br.com.cactusdigital.erp.vendas.service;

import br.com.cactusdigital.erp.vendas.client.ReservaClientRequest;
import br.com.cactusdigital.erp.vendas.event.ReservaVendaSolicitadaEvent;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.common.jpa.PaginatedFetchSupport;
import br.com.cactusdigital.erp.common.saga.SagaOrchestrator;
import br.com.cactusdigital.erp.common.saga.SagaStep;
import br.com.cactusdigital.erp.vendas.client.EstoqueClient;
import br.com.cactusdigital.erp.vendas.client.EstoqueMovimentoClientRequest;
import br.com.cactusdigital.erp.vendas.client.FinanceiroClient;
import br.com.cactusdigital.erp.vendas.client.GerarContasReceberClientRequest;
import br.com.cactusdigital.erp.vendas.client.ParcelaFinanceiroClientRequest;
import br.com.cactusdigital.erp.vendas.dto.GerarVendaDeOrcamentoRequest;
import br.com.cactusdigital.erp.vendas.dto.VendaFreteRequest;
import br.com.cactusdigital.erp.vendas.dto.VendaFreteResponse;
import br.com.cactusdigital.erp.vendas.dto.VendaItemRequest;
import br.com.cactusdigital.erp.vendas.dto.VendaItemResponse;
import br.com.cactusdigital.erp.vendas.dto.VendaRequest;
import br.com.cactusdigital.erp.vendas.dto.VendaResponse;
import br.com.cactusdigital.erp.vendas.entity.NotaFiscalTipo;
import br.com.cactusdigital.erp.vendas.entity.SituacaoOrcamento;
import br.com.cactusdigital.erp.vendas.entity.SituacaoVenda;
import br.com.cactusdigital.erp.vendas.entity.TipoPagamentoVenda;
import br.com.cactusdigital.erp.vendas.entity.VendaCabecalho;
import br.com.cactusdigital.erp.vendas.entity.VendaCondicoesPagamento;
import br.com.cactusdigital.erp.vendas.entity.VendaCondicoesParcela;
import br.com.cactusdigital.erp.vendas.entity.VendaComissao;
import br.com.cactusdigital.erp.vendas.entity.VendaFrete;
import br.com.cactusdigital.erp.vendas.entity.VendaItem;
import br.com.cactusdigital.erp.vendas.entity.VendaOrcamento;
import br.com.cactusdigital.erp.vendas.entity.VendaOrcamentoItem;
import br.com.cactusdigital.erp.vendas.entity.Vendedor;
import br.com.cactusdigital.erp.vendas.event.ContabilizacaoSolicitadaEvent;
import br.com.cactusdigital.erp.vendas.event.EstornoContabilSolicitadoEvent;
import br.com.cactusdigital.erp.vendas.exception.VendasErrorCode;
import br.com.cactusdigital.erp.vendas.mapper.VendasMapper;
import br.com.cactusdigital.erp.vendas.repository.VendaCabecalhoRepository;
import br.com.cactusdigital.erp.vendas.repository.VendaComissaoRepository;
import br.com.cactusdigital.erp.vendas.repository.VendaFreteRepository;
import br.com.cactusdigital.erp.vendas.repository.VendaItemRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.ArrayList;
import br.com.cactusdigital.erp.vendas.entity.SituacaoComissao;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Máquina de estados da venda: {@code RASCUNHO} → (confirmar) → {@code CONFIRMADA}
 * (gera {@link VendaComissao} e chama {@link EstoqueClient} — {@code SAIDA} por item no
 * controle-estoque-service, mesmo padrão exato de
 * {@code RecebimentoCompraService}/{@code EstoqueClient} da Fase 3) → {@code CANCELADA}.
 * <p>
 * <b>Cancelamento só permitido em RASCUNHO</b> — depois de confirmada, o estoque e a
 * comissão já foram gerados de verdade no controle-estoque-service; reverter isso exige
 * um fluxo de devolução com o mesmo rigor de auditoria da venda original, que só faz
 * sentido construir quando a Fase 8 (NF-e/emissão fiscal) existir — uma devolução real
 * também precisa cancelar/complementar o documento fiscal, não é só um estorno de saldo.
 */
@Service
@RequiredArgsConstructor
public class VendaService {

    private final VendaCabecalhoRepository repository;
    private final VendaItemRepository itemRepository;
    private final VendaFreteRepository freteRepository;
    private final VendaComissaoRepository comissaoRepository;
    private final CalculoComissaoService calculoComissao;
    private final VendaCondicoesPagamentoService condicoesPagamentoService;
    private final NotaFiscalTipoService notaFiscalTipoService;
    private final VendedorService vendedorService;
    private final VendaOrcamentoService orcamentoService;
    private final EstoqueClient estoqueClient;
    private final DepositoOrigemService depositoOrigemService;
    private final br.com.cactusdigital.erp.vendas.client.DisponibilidadeFilialClient disponibilidadeClient;
    private final br.com.cactusdigital.erp.vendas.client.FiscalClient fiscalClient;
    private final FinanceiroClient financeiroClient;
    private final SagaOrchestrator sagaOrchestrator;
    private final SagaAuditoriaService sagaAuditoriaService;
    private final VendasMapper mapper;
    private final ApplicationEventPublisher eventPublisher;
    private final AlcadaDescontoService alcadaService;
    private final PlatformTransactionManager transactionManager;

    /** Depois disso uma confirmação abandonada (processo caiu no meio) pode ser retomada. */
    /** Marca já vencida de confirmação pendente. Instant.EPOCH fica fora do intervalo do TIMESTAMP do MySQL. */
    static final Instant MARCA_VENCIDA = Instant.parse("2000-01-01T00:00:00Z");
    private static final Duration VALIDADE_CONFIRMACAO = Duration.ofMinutes(15);

    @Transactional(readOnly = true)
    public Page<VendaResponse> listar(Long clienteId, Pageable pageable) {
        Page<VendaCabecalho> pagina = clienteId != null
                ? repository.findByClienteId(clienteId, pageable)
                : repository.findAll(pageable);
        return PaginatedFetchSupport.comColecoesCarregadas(
                pagina, VendaCabecalho::getId, repository::buscarComItens, mapper::toResponse);
    }

    @Transactional(readOnly = true)
    public VendaResponse buscarPorId(Long id) {
        return mapper.toResponse(buscarEntidade(id));
    }

    /** Idempotente: repetir grava o mesmo valor; {@code null} limpa. Não muda situação, estoque nem títulos. */
    @Transactional
    public void registrarNfeCancelada(Long id, Long numero, java.time.Instant canceladaEm) {
        VendaCabecalho venda = buscarEntidade(id);
        venda.setNfeCanceladaNumero(numero);
        venda.setNfeCanceladaEm(canceladaEm);
    }

    @Transactional
    public VendaResponse criar(VendaRequest request) {
        VendaCabecalho venda = montarCabecalho(request);
        return mapper.toResponse(repository.save(venda));
    }

    /** Copia os itens do orçamento pra uma venda nova (em RASCUNHO) — o orçamento vira CONVERTIDO. */
    @Transactional
    public VendaResponse gerarAPartirDeOrcamento(Long orcamentoId, GerarVendaDeOrcamentoRequest request) {
        VendaOrcamento orcamento = orcamentoService.buscarEntidadeParaAtualizar(orcamentoId);
        if (orcamento.getSituacao() != SituacaoOrcamento.APROVADO) {
            throw new ConflictException(VendasErrorCode.ORCAMENTO_SITUACAO_INVALIDA);
        }
        if (orcamento.getItens().isEmpty()) {
            throw new BusinessException(VendasErrorCode.ORCAMENTO_SEM_ITENS);
        }

        orcamentoService.exigirNaValidade(orcamento);
        NotaFiscalTipo notaFiscalTipo = notaFiscalTipoService.buscarEntidade(request.notaFiscalTipoId());
        VendaCabecalho venda = VendaCabecalho.builder()
                .empresaId(request.empresaId())
                .orcamento(orcamento)
                .condicoesPagamento(orcamento.getCondicoesPagamento())
                .notaFiscalTipo(notaFiscalTipo)
                .vendedor(orcamento.getVendedor())
                .clienteId(orcamento.getClienteId())
                .transportadoraId(orcamento.getTransportadoraId())
                .formaPagamentoId(request.formaPagamentoId())
                .dataVenda(request.dataVenda() != null ? request.dataVenda() : LocalDate.now())
                .dataSaida(request.dataSaida())
                .horaSaida(request.horaSaida())
                .numeroFatura(request.numeroFatura())
                .taxaComissao(orcamento.getTaxaComissao())
                .taxaDesconto(orcamento.getTaxaDesconto())
                .tipoFrete(orcamento.getTipoFrete())
                .valorFrete(orcamento.getValorFrete())
                .observacao(orcamento.getObservacao())
                .descontoAprovado(orcamento.getDescontoAprovado())
                .descontoAprovadoPor(orcamento.getDescontoAprovadoPor())
                .situacao(SituacaoVenda.RASCUNHO)
                .build();

        // deposito_id não vem do orçamento (que não conhece estoque) — precisa ser
        // definido item a item depois, via PUT/PATCH de item ou recriação; nesta fase o
        // depósito default é resolvido só quando o item é adicionado avulso (ver
        // adicionarItem). Itens copiados do orçamento entram SEM depósito definido e
        // precisam ser complementados antes de confirmar — ver VENDA_SEM_ITENS/validação
        // de confirmar().
        disponibilidadeClient.exigirAtivos(orcamento.getItens().stream().map(VendaOrcamentoItem::getProdutoId).toList());
        for (VendaOrcamentoItem origem : orcamento.getItens()) {
            venda.getItens().add(VendaItem.builder()
                    .venda(venda)
                    .produtoId(origem.getProdutoId())
                    .depositoId(null)
                    .quantidade(origem.getQuantidade())
                    .valorUnitario(origem.getValorUnitario())
                    .taxaDesconto(origem.getTaxaDesconto())
                    .valorSubtotal(origem.getValorSubtotal())
                    .valorDesconto(origem.getValorDesconto())
                    .valorTotal(origem.getValorTotal())
                    .build());
        }
        recalcularTotais(venda);
        venda = repository.save(venda);

        orcamentoService.marcarConvertido(orcamentoId);
        return mapper.toResponse(venda);
    }

    @Transactional
    public VendaItemResponse adicionarItem(Long vendaId, VendaItemRequest request) {
        VendaCabecalho venda = buscarEntidade(vendaId);
        exigirSituacao(venda, SituacaoVenda.RASCUNHO, VendasErrorCode.VENDA_ITEM_APENAS_EM_RASCUNHO);
        exigirDisponivelNaFilial(venda, List.of(request.produtoId()));

        depositoOrigemService.exigirAcesso(venda.getEmpresaId(), request.depositoId());
        BigDecimal subtotalItem = request.quantidade().multiply(request.valorUnitario());
        // Item sem desconto próprio herda o "Desconto (%)" do cabeçalho, que sozinho não entra no total.
        BigDecimal taxa = request.taxaDesconto() != null ? request.taxaDesconto() : venda.getTaxaDesconto();
        BigDecimal descontoItem = calcularValorDesconto(subtotalItem, taxa);

        VendaItem item = VendaItem.builder()
                .venda(venda)
                .produtoId(request.produtoId())
                .depositoId(request.depositoId())
                .quantidade(request.quantidade())
                .valorUnitario(request.valorUnitario())
                .taxaDesconto(taxa)
                .valorSubtotal(subtotalItem)
                .valorDesconto(descontoItem)
                .valorTotal(subtotalItem.subtract(descontoItem))
                .build();
        // itemRepository.save(...) explícito, não só cascade — mesmo achado real de
        // VendaOrcamentoService#adicionarItem (GenerationType.IDENTITY só atribui o id
        // no INSERT de verdade, cascade+dirty-checking deixaria null até o commit).
        item = itemRepository.save(item);
        venda.getItens().add(item);
        revogarAprovacaoSeAcimaDaAlcada(venda, taxa);
        recalcularTotais(venda);
        solicitarReserva(venda);
        return mapper.toResponse(item);
    }

    @Transactional
    public void removerItem(Long vendaId, Long itemId) {
        VendaCabecalho venda = buscarEntidade(vendaId);
        exigirSituacao(venda, SituacaoVenda.RASCUNHO, VendasErrorCode.VENDA_ITEM_APENAS_EM_RASCUNHO);
        VendaItem item = buscarItemEntidade(vendaId, itemId);
        venda.getItens().remove(item);
        recalcularTotais(venda);
        solicitarReserva(venda);
    }

    /**
     * Substitui os dados de um item já existente — principal uso real: definir o
     * {@code depositoId} de um item copiado de {@link VendaOrcamento} (que não conhece
     * estoque/depósito, ver {@link #gerarAPartirDeOrcamento}), sem precisar
     * remover+readicionar. Só permitido em RASCUNHO.
     */
    @Transactional
    public VendaItemResponse atualizarItem(Long vendaId, Long itemId, VendaItemRequest request) {
        VendaCabecalho venda = buscarEntidade(vendaId);
        exigirSituacao(venda, SituacaoVenda.RASCUNHO, VendasErrorCode.VENDA_ITEM_APENAS_EM_RASCUNHO);
        VendaItem item = buscarItemEntidade(vendaId, itemId);
        if (!item.getProdutoId().equals(request.produtoId())) {
            exigirDisponivelNaFilial(venda, List.of(request.produtoId()));
        }

        if (!request.depositoId().equals(item.getDepositoId())) {
            depositoOrigemService.exigirAcesso(venda.getEmpresaId(), request.depositoId());
        }
        BigDecimal subtotalItem = request.quantidade().multiply(request.valorUnitario());
        BigDecimal descontoItem = calcularValorDesconto(subtotalItem, request.taxaDesconto());

        // Definir só o depósito (venda vinda de orçamento) mantém a aprovação herdada.
        if (!item.getProdutoId().equals(request.produtoId())
                || item.getQuantidade().compareTo(request.quantidade()) != 0
                || item.getValorUnitario().compareTo(request.valorUnitario()) != 0
                || coalesce(item.getTaxaDesconto()).compareTo(coalesce(request.taxaDesconto())) != 0) {
            revogarAprovacaoSeAcimaDaAlcada(venda, request.taxaDesconto());
        }
        item.setProdutoId(request.produtoId());
        item.setDepositoId(request.depositoId());
        item.setQuantidade(request.quantidade());
        item.setValorUnitario(request.valorUnitario());
        item.setTaxaDesconto(request.taxaDesconto());
        item.setValorSubtotal(subtotalItem);
        item.setValorDesconto(descontoItem);
        item.setValorTotal(subtotalItem.subtract(descontoItem));

        recalcularTotais(venda);
        solicitarReserva(venda);
        return mapper.toResponse(item);
    }

    @Transactional
    public VendaFreteResponse definirFrete(Long vendaId, VendaFreteRequest request) {
        VendaCabecalho venda = buscarEntidade(vendaId);
        exigirSituacao(venda, SituacaoVenda.RASCUNHO, VendasErrorCode.VENDA_ITEM_APENAS_EM_RASCUNHO);

        VendaFrete frete = freteRepository.findByVendaId(vendaId).orElseGet(() -> VendaFrete.builder().venda(venda).build());
        frete.setTransportadoraId(request.transportadoraId());
        frete.setConhecimento(request.conhecimento());
        frete.setResponsavel(request.responsavel());
        frete.setPlaca(request.placa());
        frete.setUfPlaca(request.ufPlaca());
        frete.setSeloFiscal(request.seloFiscal());
        frete.setQuantidadeVolume(request.quantidadeVolume());
        frete.setMarcaVolume(request.marcaVolume());
        frete.setEspecieVolume(request.especieVolume());
        frete.setPesoBruto(request.pesoBruto());
        frete.setPesoLiquido(request.pesoLiquido());
        return mapper.toResponse(freteRepository.save(frete));
    }

    /** Vazio quando a venda existe mas não tem frete; {@link NotFoundException} quando a venda não existe. */
    @Transactional(readOnly = true)
    public Optional<VendaFreteResponse> buscarFrete(Long vendaId) {
        buscarEntidade(vendaId);
        return freteRepository.findByVendaId(vendaId).map(mapper::toResponse);
    }

    /**
     * Confirma a venda: gera {@link VendaComissao} (taxa do {@link Vendedor} ou, se
     * existir {@link ComissaoObjetivo} pro produto no perfil do vendedor, a taxa/valor
     * específico) e orquestra, via {@link SagaOrchestrator}, o débito de estoque
     * ({@link EstoqueClient#registrarSaida}, um passo por item) seguido da geração de
     * contas a receber ({@link FinanceiroClient#gerarContasReceber}).
     * <p>
     * <b>Saga orquestrada (piloto deste padrão no monorepo)</b> — se um passo falhar, os
     * passos JÁ executados com sucesso são compensados em ordem reversa
     * ({@link EstoqueClient#registrarEntrada} desfaz cada {@code SAIDA} já debitada) antes
     * da exceção original ser relançada; toda a execução é auditada em
     * {@code SagaExecucao}/{@code SagaExecucaoPasso} (via {@link VendaSagaAuditor}),
     * consultável em {@code GET /api/v1/sagas}. Ver Javadoc de {@link SagaOrchestrator}
     * pro que isso garante e pro que continua sendo uma limitação aceita (compensação é
     * best-effort, não uma transação distribuída de verdade). {@code gerarComissao} fica
     * FORA da saga, de propósito — é escrita local (mesmo banco/transação da própria
     * {@code VendaCabecalho}), já coberta pelo rollback natural do {@code @Transactional}
     * se algo falhar antes dela, sem precisar de compensação cross-serviço.
     */
    public VendaResponse confirmar(Long id) {
        TransactionTemplate transacao = new TransactionTemplate(transactionManager);
        Reserva reserva = transacao.execute(status -> iniciarConfirmacao(id));
        AtomicBoolean pendente = new AtomicBoolean(); // sobrou efeito remoto sem desfazer
        VendaCabecalho dados = reserva.venda();
        AtomicReference<VendaResponse> resposta = new AtomicReference<>();
        try {
            exigirDisponivelNaFilial(dados, dados.getItens().stream().map(VendaItem::getProdutoId).distinct().toList());

            List<SagaStep<VendaCabecalho>> passos = construirPassosConfirmacao(dados, pendente);
            // Último passo: se a gravação local falhar, a saga compensa estoque e títulos.
            passos.add(new SagaStep<VendaCabecalho>() {
                @Override
                public String nome() {
                    return "concluir-venda";
                }

                @Override
                public void executar(VendaCabecalho v) {
                    resposta.set(transacao.execute(status -> concluirConfirmacao(id, reserva)));
                }
            });
            sagaOrchestrator.executar("CONFIRMAR_VENDA", dados, passos, new VendaSagaAuditor(sagaAuditoriaService));
        } catch (RuntimeException falha) {
            try {
                transacao.executeWithoutResult(status -> liberarConfirmacao(id, reserva.inicio(), pendente.get()));
            } catch (RuntimeException falhaAoLiberar) {
                falha.addSuppressed(falhaAoLiberar); // a marca expira sozinha
            }
            throw falha;
        }
        return resposta.get();
    }

    private record Reserva(VendaCabecalho venda, Instant inicio, Optional<AlcadaDescontoService.Aprovacao> aprovacao) {
    }

    /** Transação curta: valida e marca a venda, o que barra outra confirmação, edição ou cancelamento. */
    private Reserva iniciarConfirmacao(Long id) {
        VendaCabecalho venda = buscarEntidadeParaAtualizar(id);
        exigirSemConfirmacaoEmAndamento(venda); // uma confirmação abandonada pode ser retomada
        if (venda.getSituacao() != SituacaoVenda.RASCUNHO) {
            throw new ConflictException(VendasErrorCode.VENDA_SITUACAO_INVALIDA);
        }
        if (venda.getItens().isEmpty()) {
            throw new BusinessException(VendasErrorCode.VENDA_SEM_ITENS);
        }
        for (VendaItem item : venda.getItens()) {
            if (item.getDepositoId() == null) {
                throw new BusinessException(VendasErrorCode.VENDA_ITEM_SEM_DEPOSITO,
                        "Item de produto " + item.getProdutoId() + " sem depósito definido — não é possível confirmar a venda");
            }
        }
        var aprovacao = alcadaService.validar(venda.getVendedor(),
                venda.getItens().stream().map(VendaItem::getTaxaDesconto).toList(), venda.getDescontoAprovado());
        venda.getCondicoesPagamento().getParcelas().size(); // usadas fora da transação

        Instant inicio = Instant.now().truncatedTo(ChronoUnit.MICROS);
        venda.setConfirmacaoIniciadaEm(inicio);
        return new Reserva(venda, inicio, aprovacao);
    }

    private VendaResponse concluirConfirmacao(Long id, Reserva reserva) {
        VendaCabecalho venda = buscarEntidadeParaAtualizar(id);
        if (venda.getSituacao() != SituacaoVenda.RASCUNHO || !reserva.inicio().equals(venda.getConfirmacaoIniciadaEm())) {
            throw new ConflictException(VendasErrorCode.VENDA_CONFIRMACAO_EM_ANDAMENTO);
        }
        reserva.aprovacao().ifPresent(aprovacao -> {
            venda.setDescontoAprovado(aprovacao.taxa());
            venda.setDescontoAprovadoPor(aprovacao.aprovador());
        });
        gerarComissao(venda);
        venda.setSituacao(SituacaoVenda.CONFIRMADA);
        venda.setConfirmacaoIniciadaEm(null);

        // Contabilização automática: entregue só após o commit, nunca derruba a confirmação.
        eventPublisher.publishEvent(new ContabilizacaoSolicitadaEvent(venda.getEmpresaId(), "VENDA_FATURADA",
                venda.getId(), venda.getValorTotal(),
                venda.getDataVenda() != null ? venda.getDataVenda() : java.time.LocalDate.now(),
                "Venda #" + venda.getId()));
        return mapper.toResponse(venda);
    }

    /**
     * @param pendente sobrou efeito remoto: a marca fica já vencida, o que permite confirmar de novo (idempotente) ou
     *                 cancelar na hora, mas continua barrando a edição dos itens.
     */
    private void liberarConfirmacao(Long id, Instant inicio, boolean pendente) {
        VendaCabecalho venda = buscarEntidadeParaAtualizar(id);
        if (inicio.equals(venda.getConfirmacaoIniciadaEm())) {
            venda.setConfirmacaoIniciadaEm(pendente ? MARCA_VENCIDA : null);
        }
    }

    private void exigirSemConfirmacaoEmAndamento(VendaCabecalho venda) {
        Instant inicio = venda.getConfirmacaoIniciadaEm();
        if (inicio != null && inicio.isAfter(Instant.now().minus(VALIDADE_CONFIRMACAO))) {
            throw new ConflictException(VendasErrorCode.VENDA_CONFIRMACAO_EM_ANDAMENTO);
        }
    }

    private void exigirDisponivelNaFilial(VendaCabecalho venda, List<Long> produtoIds) {
        disponibilidadeClient.exigirAtivos(produtoIds);
        List<Long> bloqueados = disponibilidadeClient.indisponiveis(venda.getEmpresaId(), produtoIds);
        if (!bloqueados.isEmpty()) {
            throw new BusinessException(VendasErrorCode.VENDA_PRODUTO_INDISPONIVEL_NA_FILIAL,
                    "Esta filial não vende o(s) produto(s): " + bloqueados.stream().map(String::valueOf)
                            .collect(java.util.stream.Collectors.joining(", ")));
        }
    }

    private List<SagaStep<VendaCabecalho>> construirPassosConfirmacao(VendaCabecalho venda, AtomicBoolean pendente) {
        List<SagaStep<VendaCabecalho>> passos = new ArrayList<>();
        for (VendaItem item : venda.getItens()) {
            passos.add(new SagaStep<VendaCabecalho>() {
                @Override
                public String nome() {
                    return "debitar-estoque-item-" + item.getId();
                }

                @Override
                public void executar(VendaCabecalho v) {
                    try {
                        estoqueClient.registrarSaida(movimentoDeVenda(v, item, "Venda #" + v.getId()));
                    } catch (RuntimeException falha) {
                        // sem resposta a baixa pode ter sido feita, e a saga não compensa o passo que falhou
                        tentarDesfazer(() -> compensar(v), falha);
                        throw falha;
                    }
                }

                @Override
                public void compensar(VendaCabecalho v) {
                    try {
                        estoqueClient.registrarEntrada(estornoDeVenda(v, item,
                                "Estorno da venda #" + v.getId() + " (compensação de saga)", true));
                    } catch (RuntimeException falha) {
                        pendente.set(true);
                        throw falha;
                    }
                }
            });
        }
        passos.add(new SagaStep<VendaCabecalho>() {
            @Override
            public String nome() {
                return "gerar-contas-a-receber";
            }

            @Override
            public void executar(VendaCabecalho v) {
                try {
                    gerarContasReceber(v);
                } catch (RuntimeException falha) {
                    tentarDesfazer(() -> compensar(v), falha);
                    throw falha;
                }
            }

            @Override
            public void compensar(VendaCabecalho v) {
                try {
                    financeiroClient.estornarContasDeVenda(v.getId());
                } catch (RuntimeException falha) {
                    pendente.set(true);
                    throw falha;
                }
            }
        });
        return passos;
    }

    private static void tentarDesfazer(Runnable desfazer, RuntimeException falhaOriginal) {
        try {
            desfazer.run();
        } catch (RuntimeException falha) {
            falhaOriginal.addSuppressed(falha);
        }
    }

    /**
     * Baixa do item: a chave impede que a repetição (retomada da confirmação) baixe de novo. Custo nulo aqui e no estorno:
     * quem valoriza é o estoque (custo médio/FIFO); o preço de venda como custo distorcia o custo médio no cancelamento.
     */
    private static EstoqueMovimentoClientRequest movimentoDeVenda(VendaCabecalho venda, VendaItem item, String observacao) {
        return new EstoqueMovimentoClientRequest(item.getProdutoId(), item.getDepositoId(), null, null,
                "SAIDA", null, item.getQuantidade(), null, "VENDA", venda.getId(), null, observacao,
                "VENDA", venda.getId(), chaveBaixa(venda, item), chaveEstorno(venda, item), false);
    }

    /** @param somenteSeAplicada só devolve se a baixa com a chave foi mesmo feita (compensação da confirmação). */
    private static EstoqueMovimentoClientRequest estornoDeVenda(VendaCabecalho venda, VendaItem item, String observacao,
            boolean somenteSeAplicada) {
        return new EstoqueMovimentoClientRequest(item.getProdutoId(), item.getDepositoId(), null, null,
                "ENTRADA", null, item.getQuantidade(), null, "ESTORNO_VENDA", venda.getId(), null,
                observacao, somenteSeAplicada ? "VENDA" : null, somenteSeAplicada ? venda.getId() : null,
                chaveEstorno(venda, item), chaveBaixa(venda, item), somenteSeAplicada);
    }

    private static String chaveBaixa(VendaCabecalho venda, VendaItem item) {
        return "VENDA:" + venda.getId() + ":" + item.getId();
    }

    private static String chaveEstorno(VendaCabecalho venda, VendaItem item) {
        return "ESTORNO_VENDA:" + venda.getId() + ":" + item.getId();
    }

    /**
     * Gera 1 {@code ContaReceber} por parcela no {@code financeiro-service} — fecha o
     * gap registrado desde a criação desta fase (condição de pagamento/parcelas nunca
     * geravam lançamento financeiro de verdade). Divide {@code valorTotal}
     * IGUALMENTE entre as parcelas (ver Javadoc de {@link VendaCondicoesParcela} pro
     * porquê de não usar {@code taxa} como peso de distribuição) — a última parcela
     * absorve o resto da divisão pra garantir que a soma bata exatamente com
     * {@code valorTotal}, sem sobra/falta por arredondamento.
     */
    private void gerarContasReceber(VendaCabecalho venda) {
        List<VendaCondicoesParcela> parcelas = venda.getCondicoesPagamento().getParcelas();
        int quantidade = parcelas.size();
        BigDecimal valorParcela = venda.getValorTotal().divide(BigDecimal.valueOf(quantidade), 6, RoundingMode.DOWN);
        BigDecimal somaParcelas = valorParcela.multiply(BigDecimal.valueOf(quantidade));
        BigDecimal ajusteUltimaParcela = venda.getValorTotal().subtract(somaParcelas);

        List<ParcelaFinanceiroClientRequest> parcelasRequest = new ArrayList<>();
        for (int i = 0; i < quantidade; i++) {
            VendaCondicoesParcela parcela = parcelas.get(i);
            BigDecimal valor = (i == quantidade - 1) ? valorParcela.add(ajusteUltimaParcela) : valorParcela;
            LocalDate dataVencimento = venda.getDataVenda().plusDays(parcela.getDias() != null ? parcela.getDias() : 0);
            parcelasRequest.add(new ParcelaFinanceiroClientRequest(parcela.getParcela(), dataVencimento, valor));
        }

        financeiroClient.gerarContasReceber(new GerarContasReceberClientRequest(
                venda.getId(), venda.getEmpresaId(), venda.getClienteId(), venda.getDataVenda(), parcelasRequest));
    }

    /** Como na confirmação, as chamadas remotas ficam fora da transação; a marca barra operações concorrentes. */
    public VendaResponse cancelar(Long id) {
        TransactionTemplate transacao = new TransactionTemplate(transactionManager);
        Cancelamento cancelamento = transacao.execute(status -> iniciarCancelamento(id));
        if (cancelamento.concluido() != null) {
            return cancelamento.concluido();
        }
        VendaCabecalho dados = cancelamento.venda();
        AtomicReference<VendaResponse> resposta = new AtomicReference<>();
        try {
            if (cancelamento.confirmada()) {
                // A devolução por NF-e já devolveu estoque e abateu títulos; cancelar devolveria tudo de novo.
                if (fiscalClient.temDevolucao(id)) {
                    throw new ConflictException(VendasErrorCode.VENDA_COM_DEVOLUCAO);
                }
                // Desfaz a confirmação em saga: devolve o estoque item a item, cancela os títulos (estrito: se algum
                // já tem baixa, falha e a saga repõe o estoque) e só então grava o cancelamento.
                List<SagaStep<VendaCabecalho>> passos = construirPassosCancelamento(dados);
                passos.add(new SagaStep<VendaCabecalho>() {
                    @Override
                    public String nome() {
                        return "concluir-cancelamento";
                    }

                    @Override
                    public void executar(VendaCabecalho v) {
                        resposta.set(transacao.execute(status -> concluirCancelamento(id, cancelamento)));
                    }
                });
                sagaOrchestrator.executar("CANCELAR_VENDA", dados, passos, new VendaSagaAuditor(sagaAuditoriaService));
            } else {
                // Rascunho com confirmação interrompida: desfaz o que tiver sido baixado ou gerado.
                dados.getItens().forEach(item -> estoqueClient.registrarEntrada(estornoDeVenda(dados, item,
                        "Cancelamento da venda #" + id + " com confirmação interrompida", true)));
                financeiroClient.estornarContasDeVenda(id);
                resposta.set(transacao.execute(status -> concluirCancelamento(id, cancelamento)));
            }
        } catch (RuntimeException falha) {
            try {
                transacao.executeWithoutResult(
                        status -> liberarConfirmacao(id, cancelamento.inicio(), !cancelamento.confirmada()));
            } catch (RuntimeException falhaAoLiberar) {
                falha.addSuppressed(falhaAoLiberar); // a marca expira sozinha
            }
            throw falha;
        }
        return resposta.get();
    }

    private record Cancelamento(VendaCabecalho venda, Instant inicio, boolean confirmada, VendaResponse concluido) {
    }

    private Cancelamento iniciarCancelamento(Long id) {
        VendaCabecalho venda = buscarEntidadeParaAtualizar(id);
        boolean confirmada = venda.getSituacao() == SituacaoVenda.CONFIRMADA;
        if (venda.getSituacao() != SituacaoVenda.RASCUNHO && !confirmada) {
            throw new ConflictException(VendasErrorCode.VENDA_SITUACAO_INVALIDA);
        }
        exigirSemConfirmacaoEmAndamento(venda);
        if (venda.getPedidoLojaId() != null) {
            throw new ConflictException(VendasErrorCode.VENDA_DA_LOJA_VIRTUAL);
        }
        if (!confirmada && venda.getConfirmacaoIniciadaEm() == null) {
            venda.setSituacao(SituacaoVenda.CANCELADA);
            eventPublisher.publishEvent(new ReservaVendaSolicitadaEvent(venda.getId(), List.of()));
            return new Cancelamento(venda, null, false, mapper.toResponse(venda));
        }
        venda.getItens().size(); // usados fora da transação
        Instant inicio = Instant.now().truncatedTo(ChronoUnit.MICROS);
        venda.setConfirmacaoIniciadaEm(inicio);
        return new Cancelamento(venda, inicio, confirmada, null);
    }

    private VendaResponse concluirCancelamento(Long id, Cancelamento cancelamento) {
        VendaCabecalho venda = buscarEntidadeParaAtualizar(id);
        if (!cancelamento.inicio().equals(venda.getConfirmacaoIniciadaEm())) {
            throw new ConflictException(VendasErrorCode.VENDA_CONFIRMACAO_EM_ANDAMENTO);
        }
        venda.setConfirmacaoIniciadaEm(null);
        venda.setSituacao(SituacaoVenda.CANCELADA);
        if (cancelamento.confirmada()) {
            comissaoRepository.findByVendaId(venda.getId()).forEach(c -> c.setSituacao(SituacaoComissao.CANCELADO));
            // Estorno contábil: entregue só após o commit, nunca derruba o cancelamento.
            eventPublisher.publishEvent(new EstornoContabilSolicitadoEvent(venda.getEmpresaId(), "VENDA_FATURADA",
                    venda.getId(), "Venda #" + venda.getId() + " cancelada"));
        } else {
            eventPublisher.publishEvent(new ReservaVendaSolicitadaEvent(venda.getId(), List.of()));
        }
        return mapper.toResponse(venda);
    }

    private List<SagaStep<VendaCabecalho>> construirPassosCancelamento(VendaCabecalho venda) {
        List<SagaStep<VendaCabecalho>> passos = new ArrayList<>();
        for (VendaItem item : venda.getItens()) {
            passos.add(new SagaStep<VendaCabecalho>() {
                @Override
                public String nome() {
                    return "devolver-estoque-item-" + item.getId();
                }

                @Override
                public void executar(VendaCabecalho v) {
                    estoqueClient.registrarEntrada(
                            estornoDeVenda(v, item, "Cancelamento da venda #" + v.getId(), false));
                }

                @Override
                public void compensar(VendaCabecalho v) {
                    estoqueClient.registrarSaida(movimentoDeVenda(v, item,
                            "Reversão do cancelamento da venda #" + v.getId() + " (compensação de saga)"));
                }
            });
        }
        passos.add(new SagaStep<VendaCabecalho>() {
            @Override
            public String nome() {
                return "cancelar-contas-a-receber";
            }

            @Override
            public void executar(VendaCabecalho v) {
                financeiroClient.cancelarContasDeVenda(v.getId());
            }

            @Override
            public void compensar(VendaCabecalho v) {
                // Último passo: se ele falha, nada foi cancelado; se tem sucesso, não há passo posterior que falhe.
            }
        });
        return passos;
    }

    private void revogarAprovacaoSeAcimaDaAlcada(VendaCabecalho venda, BigDecimal taxa) {
        if (venda.getDescontoAprovado() == null) {
            return;
        }
        BigDecimal alcada = alcadaService.limite(venda.getVendedor());
        if (alcada != null && coalesce(taxa).compareTo(alcada) > 0) {
            venda.setDescontoAprovado(null);
            venda.setDescontoAprovadoPor(null);
        }
    }

    private void solicitarReserva(VendaCabecalho venda) {
        eventPublisher.publishEvent(new ReservaVendaSolicitadaEvent(venda.getId(), venda.getItens().stream()
                .filter(i -> i.getDepositoId() != null)
                .map(i -> new ReservaClientRequest.Item(i.getProdutoId(), i.getDepositoId(), i.getQuantidade()))
                .toList()));
    }

    private void gerarComissao(VendaCabecalho venda) {
        Vendedor vendedor = venda.getVendedor();
        BigDecimal valorComissaoTotal = BigDecimal.ZERO;
        for (VendaItem item : venda.getItens()) {
            valorComissaoTotal = valorComissaoTotal.add(
                    calculoComissao.doItem(vendedor, item.getProdutoId(), item.getQuantidade(), item.getValorTotal()));
        }

        venda.setValorComissao(valorComissaoTotal);

        if (valorComissaoTotal.signum() > 0) {
            VendaComissao comissao = VendaComissao.builder()
                    .venda(venda)
                    .vendedor(vendedor)
                    .valorVenda(venda.getValorTotal())
                    .tipoContabil(TipoPagamentoVenda.VISTA)
                    .valorComissao(valorComissaoTotal)
                    .dataLancamento(LocalDate.now())
                    .build();
            comissaoRepository.save(comissao);
        }
    }

    private VendaCabecalho montarCabecalho(VendaRequest request) {
        VendaCondicoesPagamento condicoes = condicoesPagamentoService.buscarEntidade(request.condicoesPagamentoId());
        NotaFiscalTipo notaFiscalTipo = notaFiscalTipoService.buscarEntidade(request.notaFiscalTipoId());
        Vendedor vendedor = vendedorService.buscarEntidade(request.vendedorId());

        return VendaCabecalho.builder()
                .empresaId(request.empresaId())
                .condicoesPagamento(condicoes)
                .notaFiscalTipo(notaFiscalTipo)
                .vendedor(vendedor)
                .clienteId(request.clienteId())
                .transportadoraId(request.transportadoraId())
                .formaPagamentoId(request.formaPagamentoId())
                .dataVenda(request.dataVenda() != null ? request.dataVenda() : LocalDate.now())
                .dataSaida(request.dataSaida())
                .horaSaida(request.horaSaida())
                .numeroFatura(request.numeroFatura())
                .localEntrega(request.localEntrega())
                .localCobranca(request.localCobranca())
                .tipoFrete(request.tipoFrete())
                .taxaComissao(request.taxaComissao())
                .taxaDesconto(request.taxaDesconto())
                .valorFrete(request.valorFrete())
                .valorSeguro(request.valorSeguro())
                .diaFixoParcela(request.diaFixoParcela())
                .observacao(request.observacao())
                .situacao(SituacaoVenda.RASCUNHO)
                .build();
    }

    private void recalcularTotais(VendaCabecalho venda) {
        BigDecimal subtotal = BigDecimal.ZERO;
        BigDecimal desconto = BigDecimal.ZERO;
        for (VendaItem item : venda.getItens()) {
            subtotal = subtotal.add(item.getQuantidade().multiply(item.getValorUnitario()));
            desconto = desconto.add(coalesce(item.getValorDesconto()));
        }
        BigDecimal frete = coalesce(venda.getValorFrete());
        BigDecimal seguro = coalesce(venda.getValorSeguro());

        venda.setValorSubtotal(subtotal);
        venda.setValorDesconto(desconto);
        venda.setValorTotal(subtotal.subtract(desconto).add(frete).add(seguro));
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

    private void exigirSituacao(VendaCabecalho venda, SituacaoVenda esperada, VendasErrorCode erro) {
        exigirSemConfirmacaoEmAndamento(venda);
        if (venda.getSituacao() == SituacaoVenda.RASCUNHO && venda.getConfirmacaoIniciadaEm() != null) {
            throw new ConflictException(VendasErrorCode.VENDA_CONFIRMACAO_PENDENTE);
        }
        if (venda.getSituacao() != esperada) {
            throw new ConflictException(erro);
        }
    }

    VendaItem buscarItemEntidade(Long vendaId, Long itemId) {
        return itemRepository.findById(itemId)
                .filter(candidato -> candidato.getVenda().getId().equals(vendaId))
                .orElseThrow(() -> NotFoundException.of("Item de venda", itemId));
    }

    /** Como {@link #buscarEntidade}, com {@code FOR UPDATE} — para transições de situação (confirmar/cancelar). */
    VendaCabecalho buscarEntidadeParaAtualizar(Long id) {
        return repository.buscarParaAtualizar(id).orElseThrow(() -> NotFoundException.of("Venda", id));
    }

    VendaCabecalho buscarEntidade(Long id) {
        return repository.findById(id).orElseThrow(() -> NotFoundException.of("Venda", id));
    }
}
