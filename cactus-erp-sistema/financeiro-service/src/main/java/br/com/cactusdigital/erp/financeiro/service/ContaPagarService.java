package br.com.cactusdigital.erp.financeiro.service;

import br.com.cactusdigital.erp.financeiro.dto.ParcelaCompraRequest;
import br.com.cactusdigital.erp.common.security.EscopoEmpresa;
import br.com.cactusdigital.erp.common.text.Moeda;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.common.jpa.PaginatedFetchSupport;
import br.com.cactusdigital.erp.financeiro.dto.AbaterDevolucaoRequest;
import br.com.cactusdigital.erp.financeiro.dto.AbatimentoDevolucaoResponse;
import br.com.cactusdigital.erp.financeiro.dto.AtualizarClassificacaoTituloRequest;
import br.com.cactusdigital.erp.financeiro.dto.BaixaRequest;
import br.com.cactusdigital.erp.financeiro.dto.CancelarTituloRequest;
import br.com.cactusdigital.erp.financeiro.dto.ContaPagarRequest;
import br.com.cactusdigital.erp.financeiro.dto.ContaPagarResponse;
import br.com.cactusdigital.erp.financeiro.dto.EstornarBaixaRequest;
import br.com.cactusdigital.erp.financeiro.dto.GerarContaPagarParceladaRequest;
import br.com.cactusdigital.erp.financeiro.dto.GerarContasPagarDeCompraRequest;
import br.com.cactusdigital.erp.financeiro.dto.GerarContasPagarDeNfeRequest;
import br.com.cactusdigital.erp.financeiro.dto.NovaParcelaRenegociacaoRequest;
import br.com.cactusdigital.erp.financeiro.dto.RenegociarTituloRequest;
import br.com.cactusdigital.erp.financeiro.entity.BaixaContaPagar;
import br.com.cactusdigital.erp.financeiro.entity.ContaPagar;
import br.com.cactusdigital.erp.financeiro.entity.OrigemContaPagar;
import br.com.cactusdigital.erp.financeiro.entity.OrigemMovimentoCaixa;
import br.com.cactusdigital.erp.financeiro.entity.SituacaoTitulo;
import br.com.cactusdigital.erp.financeiro.entity.TipoMovimentoCaixa;
import br.com.cactusdigital.erp.financeiro.event.ContabilizacaoSolicitadaEvent;
import br.com.cactusdigital.erp.financeiro.event.EstornoContabilSolicitadoEvent;
import br.com.cactusdigital.erp.financeiro.exception.FinanceiroErrorCode;
import br.com.cactusdigital.erp.financeiro.mapper.FinanceiroMapper;
import br.com.cactusdigital.erp.financeiro.repository.BaixaContaPagarRepository;
import br.com.cactusdigital.erp.financeiro.repository.ContaPagarRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Contas a Pagar — mesmo desenho de {@link ContaReceberService}, espelhado pro lado de
 * fornecedor. {@link #gerarDeCompra} é chamado pelo {@code gestao-compras-service} quando
 * um {@code PedidoCompra} vira {@code RECEBIDO_TOTAL} (novo client cross-serviço, mesmo
 * padrão de {@code EstoqueClient}) — idempotente por {@code pedidoCompraId}
 * ({@code origemTipo=COMPRA}, {@code origemId=pedidoCompraId}): uma segunda chamada pro
 * mesmo pedido devolve os títulos ativos, não gera duplicata. {@code MANUAL} continua sendo o único caminho de criação direta pela
 * API (ver {@link #criar}).
 * <p>
 * Desde 2026-09-06 toda {@link #registrarBaixa} gera um {@code MovimentoCaixaBanco} real
 * ({@code SAIDA}) via {@link MovimentoCaixaBancoService} — ver Javadoc de {@code BaixaContaPagar}.
 */
@Service
@RequiredArgsConstructor
public class ContaPagarService {

    private static final BigDecimal MEIO_CENTAVO = new BigDecimal("0.005");

    private final ContaPagarRepository repository;
    private final BaixaContaPagarRepository baixaRepository;
    private final ConfiguracaoFinanceiroEmpresaService configuracaoService;
    private final MovimentoCaixaBancoService movimentoService;
    private final FinanceiroMapper mapper;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional(readOnly = true)
    public Page<ContaPagarResponse> listar(Long empresaId, Long fornecedorId, Pageable pageable) {
        Page<ContaPagar> pagina;
        if (fornecedorId != null) {
            pagina = repository.findByFornecedorId(fornecedorId, pageable);
        } else if (empresaId != null) {
            pagina = repository.findByEmpresaId(empresaId, pageable);
        } else {
            pagina = repository.findAll(pageable);
        }
        return PaginatedFetchSupport.comColecoesCarregadas(
                pagina, ContaPagar::getId, repository::buscarComBaixas, this::mapComJurosMulta);
    }

    @Transactional(readOnly = true)
    public ContaPagarResponse buscarPorId(Long id) {
        return mapComJurosMulta(buscarEntidade(id));
    }

    @Transactional(readOnly = true)
    public List<ContaPagarResponse> dePedido(Long pedidoCompraId, List<Long> importacaoIds) {
        return titulosDoPedido(pedidoCompraId, importacaoIds).stream().map(this::mapComJurosMulta).toList();
    }

    private List<ContaPagar> titulosDoPedido(Long pedidoCompraId, List<Long> importacaoIds) {
        List<ContaPagar> contas = new ArrayList<>(
                repository.findByOrigemTipoAndOrigemId(OrigemContaPagar.COMPRA, pedidoCompraId));
        if (importacaoIds != null) {
            importacaoIds.forEach(id -> contas.addAll(repository.findByOrigemTipoAndOrigemId(OrigemContaPagar.NFE, id)));
        }
        contas.sort(java.util.Comparator.comparing(ContaPagar::getDataVencimento).thenComparing(ContaPagar::getId));
        return contas;
    }

    /**
     * Abate o valor devolvido nos títulos em aberto do pedido, do vencimento mais distante para o mais próximo.
     * Idempotente por devolução. O que não couber (título já pago) volta a cargo do chamador como crédito.
     */
    @Transactional
    public AbatimentoDevolucaoResponse abaterDevolucao(AbaterDevolucaoRequest request) {
        List<ContaPagar> titulos = titulosDoPedido(request.pedidoCompraId(), request.importacaoIds()).stream()
                .filter(c -> c.getEmpresaId().equals(request.empresaId()))
                .map(c -> buscarEntidadeParaAtualizar(c.getId()))
                .toList();
        List<BaixaContaPagar> anteriores = baixaRepository.findByDevolucaoCompraId(request.devolucaoId());
        if (!anteriores.isEmpty()) {
            return new AbatimentoDevolucaoResponse(anteriores.stream().filter(b -> !b.isEstornado())
                    .map(BaixaContaPagar::getValorDesconto).reduce(BigDecimal.ZERO, BigDecimal::add));
        }
        BigDecimal restante = request.valor();
        for (int i = titulos.size() - 1; i >= 0 && restante.signum() > 0; i--) {
            ContaPagar conta = titulos.get(i);
            if (conta.getSituacao() != SituacaoTitulo.ABERTA && conta.getSituacao() != SituacaoTitulo.PARCIAL) {
                continue;
            }
            BigDecimal parte = restante.min(conta.getValorSaldo());
            if (parte.signum() <= 0) {
                continue;
            }
            conta.getBaixas().add(baixaRepository.save(BaixaContaPagar.builder()
                    .contaPagar(conta)
                    .dataBaixa(LocalDate.now())
                    .valorBaixa(BigDecimal.ZERO)
                    .valorDesconto(parte)
                    .devolucaoCompraId(request.devolucaoId())
                    .observacao("Devolução ao fornecedor #" + request.devolucaoId())
                    .build()));
            recalcularTotais(conta);
            restante = restante.subtract(parte);
        }
        return new AbatimentoDevolucaoResponse(request.valor().subtract(restante));
    }

    @Transactional
    public ContaPagarResponse criar(ContaPagarRequest request) {
        ContaPagar conta = ContaPagar.builder()
                .empresaId(request.empresaId())
                .fornecedorId(request.fornecedorId())
                .origemTipo(OrigemContaPagar.MANUAL)
                .naturezaFinanceiraId(request.naturezaFinanceiraId())
                .tipoDocumentoId(request.tipoDocumentoId())
                .contaBancariaId(request.contaBancariaId())
                .numeroDocumento(request.numeroDocumento())
                .descricao(request.descricao())
                .dataEmissao(request.dataEmissao())
                .dataVencimento(request.dataVencimento())
                .descontoAte(request.descontoAte())
                .percentualDesconto(request.percentualDesconto())
                .percentualMultaAtraso(request.percentualMultaAtraso())
                .percentualJurosDiaAtraso(request.percentualJurosDiaAtraso())
                .valorOriginal(request.valorOriginal())
                .valorSaldo(request.valorOriginal())
                .build();
        return mapComJurosMulta(repository.save(conta));
    }

    /** Espelho de {@code ContaReceberService#gerarParcelado} — ver Javadoc lá. */
    @Transactional
    public List<ContaPagarResponse> gerarParcelado(GerarContaPagarParceladaRequest request) {
        int quantidade = request.quantidadeParcelas();
        List<BigDecimal> valores = Moeda.dividir(request.valorTotal(), quantidade);

        List<ContaPagar> criadas = new ArrayList<>();
        Long loteId = null;
        for (int i = 0; i < quantidade; i++) {
            int numeroParcela = i + 1;
            BigDecimal valorParcela = valores.get(i);
            LocalDate vencimento = request.primeiroVencimento().plusDays((long) request.intervaloEntreParcelasDias() * i);
            ContaPagar conta = ContaPagar.builder()
                    .empresaId(request.empresaId())
                    .fornecedorId(request.fornecedorId())
                    .origemTipo(OrigemContaPagar.MANUAL)
                    .naturezaFinanceiraId(request.naturezaFinanceiraId())
                    .tipoDocumentoId(request.tipoDocumentoId())
                    .contaBancariaId(request.contaBancariaId())
                    .numeroDocumento(numeroDocumentoParcela(request.numeroDocumento(), numeroParcela, quantidade))
                    .descricao(request.descricao())
                    .dataEmissao(request.dataEmissao())
                    .dataVencimento(vencimento)
                    .descontoAte(request.descontoAte())
                    .percentualDesconto(request.percentualDesconto())
                    .percentualMultaAtraso(request.percentualMultaAtraso())
                    .percentualJurosDiaAtraso(request.percentualJurosDiaAtraso())
                    .valorOriginal(valorParcela)
                    .valorSaldo(valorParcela)
                    .build();
            conta = repository.save(conta);
            if (loteId == null) {
                loteId = conta.getId();
            }
            conta.setLoteId(loteId);
            criadas.add(conta);
        }
        return criadas.stream().map(this::mapComJurosMulta).toList();
    }

    /** 1 {@link ContaPagar} por parcela — chamado pelo {@code gestao-compras-service}. */
    @Transactional
    public List<ContaPagarResponse> gerarDeCompra(GerarContasPagarDeCompraRequest request) {
        // Repetição do recebimento devolve os títulos ativos; os cancelados (compensação) não impedem gerar de novo.
        List<ContaPagar> ativas = repository.findByOrigemTipoAndOrigemId(OrigemContaPagar.COMPRA, request.pedidoCompraId())
                .stream().filter(c -> c.getSituacao() != SituacaoTitulo.CANCELADA).toList();
        if (!ativas.isEmpty()) {
            return ativas.stream().map(this::mapComJurosMulta).toList();
        }

        return emCentavos(request.parcelas()).stream()
                .map(parcela -> {
                    ContaPagar conta = ContaPagar.builder()
                            .empresaId(request.empresaId())
                            .fornecedorId(request.fornecedorId())
                            .origemTipo(OrigemContaPagar.COMPRA)
                            .origemId(request.pedidoCompraId())
                            // "Compra #<id> - Parcela <n>", não "Pedido de compra #..." — mesmo
                            // orçamento de tamanho que ContaReceberService usa pra "Venda #<id>
                            // - Parcela <n>" (numero_documento é VARCHAR(30); a versão verbosa
                            // estourava a coluna — achado real ao validar ao vivo, 2026-09-05).
                            .numeroDocumento("Compra #" + request.pedidoCompraId() + " - Parcela " + parcela.numeroParcela())
                            .descricao("Parcela " + parcela.numeroParcela() + " do pedido de compra #" + request.pedidoCompraId())
                            .dataEmissao(request.dataEmissao())
                            .dataVencimento(parcela.dataVencimento())
                            .valorOriginal(parcela.valor())
                            .valorSaldo(parcela.valor())
                            .build();
                    return mapComJurosMulta(repository.save(conta));
                })
                .toList();
    }

    /** Duplicatas de uma NF-e importada. Só título vivo conta para a idempotência: a nota pode ser reimportada depois do estorno. */
    @Transactional
    public List<ContaPagarResponse> gerarDeNfe(GerarContasPagarDeNfeRequest request) {
        boolean jaGerou = repository.findByOrigemTipoAndOrigemId(OrigemContaPagar.NFE, request.importacaoId()).stream()
                .anyMatch(c -> c.getSituacao() != SituacaoTitulo.CANCELADA);
        if (jaGerou) {
            throw new ConflictException(FinanceiroErrorCode.COMPRA_JA_GEROU_CONTAS_PAGAR);
        }
        return emCentavos(request.parcelas()).stream()
                .map(parcela -> mapComJurosMulta(repository.save(ContaPagar.builder()
                        .empresaId(request.empresaId())
                        .fornecedorId(request.fornecedorId())
                        .origemTipo(OrigemContaPagar.NFE)
                        .origemId(request.importacaoId())
                        .numeroDocumento("NF " + request.numeroNota() + " - Parcela " + parcela.numeroParcela())
                        .descricao("Parcela " + parcela.numeroParcela() + " da NF-e " + request.numeroNota())
                        .dataEmissao(request.dataEmissao())
                        .dataVencimento(parcela.dataVencimento())
                        .valorOriginal(parcela.valor())
                        .valorSaldo(parcela.valor())
                        .build())))
                .toList();
    }

    /** Tudo ou nada: título com baixa (ou renegociado) impede o estorno da entrada. */
    @Transactional
    public int estornarPorNfe(Long importacaoId) {
        List<ContaPagar> contas = repository.findByOrigemTipoAndOrigemId(OrigemContaPagar.NFE, importacaoId).stream()
                .filter(c -> c.getSituacao() != SituacaoTitulo.CANCELADA)
                .toList();
        boolean pago = contas.stream().anyMatch(c -> c.getSituacao() == SituacaoTitulo.RENEGOCIADA
                || c.getBaixas().stream().anyMatch(b -> !b.isEstornado()));
        if (pago) {
            throw new ConflictException(FinanceiroErrorCode.TITULO_JA_QUITADO,
                    "Há parcela da nota paga ou renegociada; estorne a baixa antes de estornar a entrada");
        }
        for (ContaPagar conta : contas) {
            conta.setSituacao(SituacaoTitulo.CANCELADA);
            conta.setMotivoEncerramento("Estorno da entrada da NF-e (importação #" + importacaoId + ")");
        }
        return contas.size();
    }

    /** Espelho de {@code ContaReceberService#estornarPorVenda} — ver Javadoc lá. Compensação de {@link #gerarDeCompra}, chamada pela saga orquestrada do {@code gestao-compras-service} (ver {@code common.saga.SagaOrchestrator}/{@code RecebimentoCompraService#registrar}). */
    @Transactional
    public int estornarPorCompra(Long pedidoCompraId) {
        List<ContaPagar> contas = repository.findByOrigemTipoAndOrigemId(OrigemContaPagar.COMPRA, pedidoCompraId);
        int canceladas = 0;
        for (ContaPagar conta : contas) {
            boolean cancelavel = conta.getSituacao() != SituacaoTitulo.CANCELADA
                    && conta.getSituacao() != SituacaoTitulo.RENEGOCIADA
                    && conta.getBaixas().stream().noneMatch(b -> !b.isEstornado());
            if (cancelavel) {
                conta.setSituacao(SituacaoTitulo.CANCELADA);
                conta.setMotivoEncerramento("Compensação de saga — falha ao confirmar o recebimento do pedido de compra #" + pedidoCompraId + " no gestao-compras-service");
                canceladas++;
            }
        }
        return canceladas;
    }

    /** Espelho de {@code ContaReceberService#atualizarClassificacao} — ver Javadoc lá. */
    @Transactional
    public ContaPagarResponse atualizarClassificacao(Long id, AtualizarClassificacaoTituloRequest request) {
        ContaPagar conta = buscarEntidade(id);
        conta.setNaturezaFinanceiraId(request.naturezaFinanceiraId());
        conta.setTipoDocumentoId(request.tipoDocumentoId());
        conta.setContaBancariaId(request.contaBancariaId());
        conta.setDescontoAte(request.descontoAte());
        conta.setPercentualDesconto(request.percentualDesconto());
        conta.setPercentualMultaAtraso(request.percentualMultaAtraso());
        conta.setPercentualJurosDiaAtraso(request.percentualJurosDiaAtraso());
        return mapComJurosMulta(conta);
    }

    /** Espelho de {@code ContaReceberService#registrarBaixa} — ver Javadoc lá (aqui gera
     * {@code SAIDA}, não {@code ENTRADA}). */
    @Transactional
    public ContaPagarResponse registrarBaixa(Long id, BaixaRequest request) {
        ContaPagar conta = buscarEntidadeParaAtualizar(id);
        exigirTituloBaixavel(conta);

        LocalDate dataBaixa = request.dataBaixa() != null ? request.dataBaixa() : LocalDate.now();
        BigDecimal valorDesconto = valorDescontoValidado(conta, request, dataBaixa);

        BaixaContaPagar baixa = baixaRepository.save(BaixaContaPagar.builder()
                .contaPagar(conta)
                .dataBaixa(dataBaixa)
                .valorBaixa(request.valorBaixa())
                .valorDesconto(valorDesconto)
                .formaPagamentoId(request.formaPagamentoId())
                .contaBancariaId(request.contaBancariaId())
                .chequeEmitidoId(request.chequeEmitidoId())
                .observacao(request.observacao())
                .usuarioId(EscopoEmpresa.usuarioOu(request.usuarioId()))
                .build());
        conta.getBaixas().add(baixa);

        movimentoService.registrar(request.contaBancariaId(), TipoMovimentoCaixa.SAIDA, OrigemMovimentoCaixa.BAIXA_CONTA_PAGAR,
                baixa.getId(), request.valorBaixa(), dataBaixa, historicoBaixa(conta), EscopoEmpresa.usuarioOu(request.usuarioId()));

        // Contabilização automática: entregue só após o commit, nunca derruba a baixa.
        eventPublisher.publishEvent(new ContabilizacaoSolicitadaEvent(conta.getEmpresaId(), "CONTA_PAGAR_BAIXADA",
                baixa.getId(), request.valorBaixa(), dataBaixa,
                conta.getNumeroDocumento() != null && !conta.getNumeroDocumento().isBlank()
                        ? conta.getNumeroDocumento() : "Título #" + conta.getId()));

        recalcularTotais(conta);
        return mapComJurosMulta(conta);
    }

    /** Espelho de {@code ContaReceberService#estornarBaixa} — ver Javadoc lá (gera
     * {@code ENTRADA} compensatória, não {@code SAIDA}). */
    @Transactional
    public ContaPagarResponse estornarBaixa(Long id, Long baixaId, EstornarBaixaRequest request) {
        ContaPagar conta = buscarEntidadeParaAtualizar(id);
        BaixaContaPagar baixa = conta.getBaixas().stream()
                .filter(b -> b.getId().equals(baixaId))
                .findFirst()
                .orElseThrow(() -> NotFoundException.of("Baixa de conta a pagar", baixaId));
        if (baixa.isEstornado()) {
            throw new ConflictException(FinanceiroErrorCode.BAIXA_JA_ESTORNADA);
        }

        baixa.setEstornado(true);
        baixa.setDataEstorno(LocalDate.now());
        baixa.setMotivoEstorno(request.motivo());

        // Estorno contábil: entregue só após o commit, nunca derruba o estorno da baixa.
        eventPublisher.publishEvent(new EstornoContabilSolicitadoEvent(conta.getEmpresaId(), "CONTA_PAGAR_BAIXADA",
                baixa.getId(), request.motivo()));

        if (baixa.getContaBancariaId() != null) {
            movimentoService.registrar(baixa.getContaBancariaId(), TipoMovimentoCaixa.ENTRADA, OrigemMovimentoCaixa.ESTORNO_BAIXA_PAGAR,
                    baixa.getId(), baixa.getValorBaixa(), LocalDate.now(),
                    "Estorno da baixa #" + baixa.getId() + " do título #" + conta.getId(), baixa.getUsuarioId());
        }

        recalcularTotais(conta);
        return mapComJurosMulta(conta);
    }

    @Transactional
    public ContaPagarResponse cancelar(Long id, CancelarTituloRequest request) {
        ContaPagar conta = buscarEntidadeParaAtualizar(id);
        if (conta.getSituacao() == SituacaoTitulo.CANCELADA) {
            throw new ConflictException(FinanceiroErrorCode.TITULO_CANCELADO);
        }
        if (conta.getSituacao() == SituacaoTitulo.RENEGOCIADA) {
            throw new ConflictException(FinanceiroErrorCode.TITULO_RENEGOCIADO);
        }
        boolean temBaixaAtiva = conta.getBaixas().stream().anyMatch(b -> !b.isEstornado());
        if (temBaixaAtiva) {
            throw new ConflictException(FinanceiroErrorCode.TITULO_JA_TEM_BAIXA_PARA_CANCELAR);
        }
        conta.setSituacao(SituacaoTitulo.CANCELADA);
        conta.setMotivoEncerramento(request.motivo());
        return mapComJurosMulta(conta);
    }

    /** Espelho de {@code ContaReceberService#renegociar} — ver Javadoc lá. */
    @Transactional
    public ContaPagarResponse renegociar(Long id, RenegociarTituloRequest request) {
        ContaPagar original = buscarEntidadeParaAtualizar(id);
        if (original.getSituacao() != SituacaoTitulo.ABERTA && original.getSituacao() != SituacaoTitulo.PARCIAL) {
            throw new ConflictException(FinanceiroErrorCode.TITULO_NAO_PODE_SER_RENEGOCIADO);
        }
        BigDecimal somaNovas = request.novasParcelas().stream()
                .map(NovaParcelaRenegociacaoRequest::valor)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (somaNovas.compareTo(Moeda.centavos(original.getValorSaldo())) != 0) {
            throw new BusinessException(FinanceiroErrorCode.SOMA_NOVAS_PARCELAS_DIVERGE_DO_SALDO);
        }

        Long loteId = null;
        int numero = 1;
        for (NovaParcelaRenegociacaoRequest parcela : request.novasParcelas()) {
            ContaPagar nova = ContaPagar.builder()
                    .empresaId(original.getEmpresaId())
                    .fornecedorId(original.getFornecedorId())
                    .origemTipo(OrigemContaPagar.RENEGOCIACAO)
                    .origemId(original.getId())
                    .naturezaFinanceiraId(original.getNaturezaFinanceiraId())
                    .tipoDocumentoId(original.getTipoDocumentoId())
                    .contaBancariaId(original.getContaBancariaId())
                    .numeroDocumento("Renegociação #" + original.getId() + " - Parcela " + numero)
                    .descricao("Renegociação do título #" + original.getId() + ": " + request.motivo())
                    .dataEmissao(LocalDate.now())
                    .dataVencimento(parcela.dataVencimento())
                    .valorOriginal(parcela.valor())
                    .valorSaldo(parcela.valor())
                    .build();
            nova = repository.save(nova);
            if (loteId == null) {
                loteId = nova.getId();
            }
            nova.setLoteId(loteId);
            numero++;
        }

        original.setSituacao(SituacaoTitulo.RENEGOCIADA);
        original.setMotivoEncerramento(request.motivo());
        return mapComJurosMulta(original);
    }

    /** Quem chama pode dividir com mais casas; o título fica em centavos sem mudar a soma. */
    private static List<ParcelaCompraRequest> emCentavos(List<ParcelaCompraRequest> parcelas) {
        List<BigDecimal> valores = Moeda.arredondar(parcelas.stream().map(ParcelaCompraRequest::valor).toList());
        return java.util.stream.IntStream.range(0, parcelas.size())
                .mapToObj(i -> new ParcelaCompraRequest(parcelas.get(i).numeroParcela(), parcelas.get(i).dataVencimento(), valores.get(i)))
                .toList();
    }

    private void exigirTituloBaixavel(ContaPagar conta) {
        if (conta.getSituacao() == SituacaoTitulo.PAGA) {
            throw new ConflictException(FinanceiroErrorCode.TITULO_JA_QUITADO);
        }
        if (conta.getSituacao() == SituacaoTitulo.CANCELADA) {
            throw new ConflictException(FinanceiroErrorCode.TITULO_CANCELADO);
        }
        if (conta.getSituacao() == SituacaoTitulo.RENEGOCIADA) {
            throw new ConflictException(FinanceiroErrorCode.TITULO_RENEGOCIADO);
        }
    }

    /** Espelho de {@code ContaReceberService#valorDescontoValidado} — ver Javadoc lá. */
    private BigDecimal valorDescontoValidado(ContaPagar conta, BaixaRequest request, LocalDate dataBaixa) {
        BigDecimal valorDesconto = request.valorDesconto() != null ? request.valorDesconto() : BigDecimal.ZERO;
        if (valorDesconto.compareTo(BigDecimal.ZERO) > 0
                && (conta.getDescontoAte() == null || dataBaixa.isAfter(conta.getDescontoAte()))) {
            throw new BusinessException(FinanceiroErrorCode.DESCONTO_FORA_DO_PRAZO);
        }
        BigDecimal totalAbatido = request.valorBaixa().add(valorDesconto);
        if (totalAbatido.compareTo(Moeda.centavos(conta.getValorSaldo())) > 0) {
            FinanceiroErrorCode erro = valorDesconto.compareTo(BigDecimal.ZERO) > 0
                    ? FinanceiroErrorCode.VALOR_BAIXA_MAIS_DESCONTO_MAIOR_QUE_SALDO
                    : FinanceiroErrorCode.VALOR_BAIXA_MAIOR_QUE_SALDO;
            throw new BusinessException(erro);
        }
        return valorDesconto;
    }

    private String historicoBaixa(ContaPagar conta) {
        return "Pagamento título #" + conta.getId() + (conta.getNumeroDocumento() != null ? " (" + conta.getNumeroDocumento() + ")" : "");
    }

    private String numeroDocumentoParcela(String base, int numeroParcela, int totalParcelas) {
        if (base == null || base.isBlank()) {
            return "Parcela " + numeroParcela + "/" + totalParcelas;
        }
        return base + " - Parcela " + numeroParcela + "/" + totalParcelas;
    }

    /** Resolve {@code ConfiguracaoFinanceiroEmpresa} da empresa do título e decora a
     * resposta com juros/multa calculados — mesmo desenho de
     * {@code ContaReceberService#mapComJurosMulta}. Usa o override do próprio título
     * quando presente, senão cai pro default da empresa. */
    private ContaPagarResponse mapComJurosMulta(ContaPagar conta) {
        BigDecimal percentualMulta = conta.getPercentualMultaAtraso() != null
                ? conta.getPercentualMultaAtraso() : configuracaoService.percentualMultaDaEmpresa(conta.getEmpresaId());
        BigDecimal percentualJurosDia = conta.getPercentualJurosDiaAtraso() != null
                ? conta.getPercentualJurosDiaAtraso() : configuracaoService.percentualJurosDiaDaEmpresa(conta.getEmpresaId());
        return mapper.toResponse(conta, percentualMulta, percentualJurosDia);
    }

    /** Mesmo desenho de {@code ContaReceberService#recalcularTotais} — ver Javadoc lá. */
    private void recalcularTotais(ContaPagar conta) {
        BigDecimal valorPago = BigDecimal.ZERO;
        BigDecimal valorDescontoTotal = BigDecimal.ZERO;
        for (BaixaContaPagar baixa : conta.getBaixas()) {
            if (!baixa.isEstornado()) {
                valorPago = valorPago.add(baixa.getValorBaixa());
                valorDescontoTotal = valorDescontoTotal.add(baixa.getValorDesconto());
            }
        }
        conta.setValorPago(valorPago);
        conta.setValorDesconto(valorDescontoTotal);
        BigDecimal totalAbatido = valorPago.add(valorDescontoTotal);
        BigDecimal saldo = conta.getValorOriginal().subtract(totalAbatido);
        // Título antigo com fração de centavo (ex.: 13,991) quita ao receber 13,99.
        conta.setValorSaldo(saldo.abs().compareTo(MEIO_CENTAVO) < 0 ? BigDecimal.ZERO : saldo);
        if (conta.getSituacao() != SituacaoTitulo.CANCELADA && conta.getSituacao() != SituacaoTitulo.RENEGOCIADA) {
            SituacaoTitulo novaSituacao;
            if (conta.getValorSaldo().compareTo(BigDecimal.ZERO) <= 0) {
                novaSituacao = SituacaoTitulo.PAGA;
            } else if (totalAbatido.compareTo(BigDecimal.ZERO) > 0) {
                novaSituacao = SituacaoTitulo.PARCIAL;
            } else {
                novaSituacao = SituacaoTitulo.ABERTA;
            }
            conta.setSituacao(novaSituacao);
        }
    }

    /** Como {@link #buscarEntidade}, com {@code FOR UPDATE} — para operações que mudam saldo/situação do título. */
    ContaPagar buscarEntidadeParaAtualizar(Long id) {
        return repository.buscarParaAtualizar(id).orElseThrow(() -> NotFoundException.of("Conta a pagar", id));
    }

    ContaPagar buscarEntidade(Long id) {
        return repository.findById(id).orElseThrow(() -> NotFoundException.of("Conta a pagar", id));
    }
}
