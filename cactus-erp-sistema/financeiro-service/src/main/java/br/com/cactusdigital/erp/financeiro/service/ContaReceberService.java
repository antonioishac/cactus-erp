package br.com.cactusdigital.erp.financeiro.service;

import br.com.cactusdigital.erp.financeiro.dto.ParcelaVendaRequest;
import br.com.cactusdigital.erp.common.security.EscopoEmpresa;
import br.com.cactusdigital.erp.common.text.Moeda;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.common.jpa.PaginatedFetchSupport;
import br.com.cactusdigital.erp.financeiro.dto.AtualizarClassificacaoTituloRequest;
import br.com.cactusdigital.erp.financeiro.dto.BaixaRequest;
import br.com.cactusdigital.erp.financeiro.dto.CancelarTituloRequest;
import br.com.cactusdigital.erp.financeiro.dto.ContaReceberRequest;
import br.com.cactusdigital.erp.financeiro.dto.ContaReceberResponse;
import br.com.cactusdigital.erp.financeiro.dto.EstornarBaixaRequest;
import br.com.cactusdigital.erp.financeiro.dto.GerarContaReceberParceladaRequest;
import br.com.cactusdigital.erp.financeiro.dto.GerarContasReceberDeVendaRequest;
import br.com.cactusdigital.erp.financeiro.dto.NovaParcelaRenegociacaoRequest;
import br.com.cactusdigital.erp.financeiro.dto.RenegociarTituloRequest;
import br.com.cactusdigital.erp.financeiro.entity.BaixaContaReceber;
import br.com.cactusdigital.erp.financeiro.entity.ContaReceber;
import br.com.cactusdigital.erp.financeiro.entity.OrigemContaReceber;
import br.com.cactusdigital.erp.financeiro.entity.OrigemMovimentoCaixa;
import br.com.cactusdigital.erp.financeiro.entity.SituacaoTitulo;
import br.com.cactusdigital.erp.financeiro.entity.TipoMovimentoCaixa;
import br.com.cactusdigital.erp.financeiro.event.ContabilizacaoSolicitadaEvent;
import br.com.cactusdigital.erp.financeiro.event.EstornoContabilSolicitadoEvent;
import br.com.cactusdigital.erp.financeiro.exception.FinanceiroErrorCode;
import br.com.cactusdigital.erp.financeiro.mapper.FinanceiroMapper;
import br.com.cactusdigital.erp.financeiro.repository.BaixaContaReceberRepository;
import br.com.cactusdigital.erp.financeiro.repository.ContaReceberRepository;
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
 * Contas a Receber — fecha o gap registrado desde a Fase 7, ver Javadoc de
 * {@link ContaReceber}. {@link #gerarDeVenda} é chamado pelo {@code vendas-service} ao
 * confirmar uma venda (novo client cross-serviço, mesmo padrão de
 * {@code EstoqueClient}) — idempotente por {@code vendaId} ({@code origemTipo=VENDA},
 * {@code origemId=vendaId}): uma segunda chamada pra mesma venda é rejeitada
 * ({@link FinanceiroErrorCode#VENDA_JA_GEROU_CONTAS_RECEBER}), não gera duplicata.
 * <p>
 * Desde 2026-09-06 toda {@link #registrarBaixa} gera um {@code MovimentoCaixaBanco} real
 * via {@link MovimentoCaixaBancoService} — ver Javadoc de {@code BaixaContaReceber}.
 */
@Service
@RequiredArgsConstructor
public class ContaReceberService {

    private static final BigDecimal MEIO_CENTAVO = new BigDecimal("0.005");

    private final ContaReceberRepository repository;
    private final BaixaContaReceberRepository baixaRepository;
    private final ConfiguracaoFinanceiroEmpresaService configuracaoService;
    private final MovimentoCaixaBancoService movimentoService;
    private final br.com.cactusdigital.erp.financeiro.repository.ContaBancariaRepository contaBancariaRepository;
    private final FinanceiroMapper mapper;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional(readOnly = true)
    public Page<ContaReceberResponse> listar(Long empresaId, Long clienteId, Pageable pageable) {
        Page<ContaReceber> pagina;
        if (clienteId != null) {
            pagina = repository.findByClienteId(clienteId, pageable);
        } else if (empresaId != null) {
            pagina = repository.findByEmpresaId(empresaId, pageable);
        } else {
            pagina = repository.findAll(pageable);
        }
        return PaginatedFetchSupport.comColecoesCarregadas(
                pagina, ContaReceber::getId, repository::buscarComBaixas, this::mapComJurosMulta);
    }

    /** Títulos de uma venda (parcelas, ICMS-ST e os que vieram de renegociação deles), por vencimento. */
    @Transactional(readOnly = true)
    public List<ContaReceberResponse> listarDeVenda(Long vendaId) {
        List<ContaReceber> titulos = titulosDaVenda(vendaId);
        for (int i = 0; i < titulos.size(); i++) {
            titulos.addAll(repository.findByOrigemTipoAndOrigemId(OrigemContaReceber.RENEGOCIACAO, titulos.get(i).getId()));
        }
        return titulos.stream()
                .sorted(java.util.Comparator.comparing(ContaReceber::getDataVencimento).thenComparing(ContaReceber::getId))
                .map(this::mapComJurosMulta)
                .toList();
    }

    @Transactional(readOnly = true)
    public ContaReceberResponse buscarPorId(Long id) {
        return mapComJurosMulta(buscarEntidade(id));
    }

    @Transactional
    public ContaReceberResponse criar(ContaReceberRequest request) {
        ContaReceber conta = ContaReceber.builder()
                .empresaId(request.empresaId())
                .clienteId(request.clienteId())
                .origemTipo(OrigemContaReceber.MANUAL)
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

    /**
     * Parcelamento nativo pra lançamento manual — fecha o gap contra
     * {@code FIN_LANCAMENTO_RECEBER} do fenix.sql (cabeçalho com quantidade/primeiro
     * vencimento/intervalo). Valor dividido igualmente, última parcela absorve o resto
     * da divisão (mesmo critério de {@link #gerarDeVenda}/{@code ContaPagarService#gerarDeCompra}).
     * As N parcelas compartilham {@code loteId} (aponta pro id da primeira, inclusive nela mesma).
     */
    @Transactional
    public List<ContaReceberResponse> gerarParcelado(GerarContaReceberParceladaRequest request) {
        int quantidade = request.quantidadeParcelas();
        List<BigDecimal> valores = Moeda.dividir(request.valorTotal(), quantidade);

        List<ContaReceber> criadas = new ArrayList<>();
        Long loteId = null;
        for (int i = 0; i < quantidade; i++) {
            int numeroParcela = i + 1;
            BigDecimal valorParcela = valores.get(i);
            LocalDate vencimento = request.primeiroVencimento().plusDays((long) request.intervaloEntreParcelasDias() * i);
            ContaReceber conta = ContaReceber.builder()
                    .empresaId(request.empresaId())
                    .clienteId(request.clienteId())
                    .origemTipo(OrigemContaReceber.MANUAL)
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

    /** 1 {@link ContaReceber} por parcela — chamado pelo {@code vendas-service}. */
    @Transactional
    public List<ContaReceberResponse> gerarDeVenda(GerarContasReceberDeVendaRequest request) {
        // Retomada de uma confirmação interrompida devolve os títulos ativos; os cancelados não impedem gerar de novo.
        List<ContaReceber> ativas = repository.findByOrigemTipoAndOrigemId(OrigemContaReceber.VENDA, request.vendaId())
                .stream().filter(c -> c.getSituacao() != SituacaoTitulo.CANCELADA).toList();
        if (!ativas.isEmpty()) {
            return ativas.stream().map(this::mapComJurosMulta).toList();
        }

        return emCentavos(request.parcelas()).stream()
                .map(parcela -> {
                    ContaReceber conta = ContaReceber.builder()
                            .empresaId(request.empresaId())
                            .clienteId(request.clienteId())
                            .origemTipo(OrigemContaReceber.VENDA)
                            .origemId(request.vendaId())
                            .numeroDocumento("Venda #" + request.vendaId() + " - Parcela " + parcela.numeroParcela())
                            .descricao("Parcela " + parcela.numeroParcela() + " da venda #" + request.vendaId())
                            .dataEmissao(request.dataEmissao())
                            .dataVencimento(parcela.dataVencimento())
                            .valorOriginal(parcela.valor())
                            .valorSaldo(parcela.valor())
                            .build();
                    return mapComJurosMulta(repository.save(conta));
                })
                .toList();
    }

    /** Títulos da OS encerrada. Idempotente: com título ativo, devolve os existentes. */
    @Transactional
    public List<ContaReceberResponse> gerarDeOs(br.com.cactusdigital.erp.financeiro.dto.GerarContasReceberDeOsRequest request) {
        List<ContaReceber> ativas = repository.findByOrigemTipoAndOrigemId(OrigemContaReceber.ORDEM_SERVICO, request.osId())
                .stream().filter(c -> c.getSituacao() != SituacaoTitulo.CANCELADA).toList();
        if (!ativas.isEmpty()) {
            return ativas.stream().map(this::mapComJurosMulta).toList();
        }
        return emCentavos(request.parcelas()).stream()
                .map(parcela -> mapComJurosMulta(repository.save(ContaReceber.builder()
                        .empresaId(request.empresaId())
                        .clienteId(request.clienteId())
                        .origemTipo(OrigemContaReceber.ORDEM_SERVICO)
                        .origemId(request.osId())
                        .numeroDocumento("OS #" + request.osId() + " - Parcela " + parcela.numeroParcela())
                        .descricao("Parcela " + parcela.numeroParcela() + " da ordem de serviço #" + request.osId())
                        .dataEmissao(request.dataEmissao())
                        .dataVencimento(parcela.dataVencimento())
                        .valorOriginal(parcela.valor())
                        .valorSaldo(parcela.valor())
                        .build())))
                .toList();
    }

    /** OS reaberta: 409 se algum título tem baixa ou foi renegociado. Idempotente. */
    @Transactional
    public int cancelarPorOs(Long osId) {
        return cancelarEstrito(OrigemContaReceber.ORDEM_SERVICO, osId, "OS #" + osId + " reaberta");
    }

    /** Título de um pedido pago na loja virtual. Idempotente: a loja reenvia quando não recebe a resposta. */
    @Transactional
    public ContaReceberResponse gerarDePedidoLoja(br.com.cactusdigital.erp.financeiro.dto.GerarContaReceberPedidoLojaRequest request) {
        List<ContaReceber> existentes = repository.findByOrigemTipoAndOrigemId(OrigemContaReceber.PEDIDO_LOJA, request.pedidoId());
        if (!existentes.isEmpty()) {
            return mapComJurosMulta(existentes.getFirst());
        }
        ContaReceber conta = ContaReceber.builder()
                .empresaId(request.empresaId())
                .clienteId(request.clienteId())
                .origemTipo(OrigemContaReceber.PEDIDO_LOJA)
                .origemId(request.pedidoId())
                .numeroDocumento("Pedido loja #" + request.pedidoId())
                .descricao("Pedido #" + request.pedidoId() + " da loja virtual")
                .dataEmissao(request.dataEmissao())
                .dataVencimento(request.dataVencimento())
                .valorOriginal(request.valor())
                .valorSaldo(request.valor())
                .build();
        return mapComJurosMulta(repository.save(conta));
    }

    /** Fecha a lacuna de títulos nascidos de integração (VENDA), que não tem como informar
     * natureza/tipo de documento no momento da geração automática. Nunca mexe em
     * valor/vencimento/situação. */
    @Transactional
    public ContaReceberResponse atualizarClassificacao(Long id, AtualizarClassificacaoTituloRequest request) {
        ContaReceber conta = buscarEntidade(id);
        conta.setNaturezaFinanceiraId(request.naturezaFinanceiraId());
        conta.setTipoDocumentoId(request.tipoDocumentoId());
        conta.setContaBancariaId(request.contaBancariaId());
        conta.setDescontoAte(request.descontoAte());
        conta.setPercentualDesconto(request.percentualDesconto());
        conta.setPercentualMultaAtraso(request.percentualMultaAtraso());
        conta.setPercentualJurosDiaAtraso(request.percentualJurosDiaAtraso());
        return mapComJurosMulta(conta);
    }

    /** Registra recebimento parcial/total — recalcula {@code valorPago}/{@code valorSaldo}/
     * {@code situacao} a partir das baixas ativas (ver {@link #recalcularTotais}) e gera um
     * {@code MovimentoCaixaBanco} real ({@code ENTRADA}) na conta bancária informada. */
    @Transactional
    public ContaReceberResponse registrarBaixa(Long id, BaixaRequest request) {
        ContaReceber conta = buscarEntidadeParaAtualizar(id);
        exigirTituloBaixavel(conta);

        LocalDate dataBaixa = request.dataBaixa() != null ? request.dataBaixa() : LocalDate.now();
        BigDecimal valorDesconto = valorDescontoValidado(conta, request, dataBaixa);

        BaixaContaReceber baixa = baixaRepository.save(BaixaContaReceber.builder()
                .contaReceber(conta)
                .dataBaixa(dataBaixa)
                .valorBaixa(request.valorBaixa())
                .valorDesconto(valorDesconto)
                .formaPagamentoId(request.formaPagamentoId())
                .contaBancariaId(request.contaBancariaId())
                .chequeRecebidoId(request.chequeRecebidoId())
                .observacao(request.observacao())
                .usuarioId(EscopoEmpresa.usuarioOu(request.usuarioId()))
                .build());
        conta.getBaixas().add(baixa);

        movimentoService.registrar(request.contaBancariaId(), TipoMovimentoCaixa.ENTRADA, OrigemMovimentoCaixa.BAIXA_CONTA_RECEBER,
                baixa.getId(), request.valorBaixa(), dataBaixa, historicoBaixa(conta), EscopoEmpresa.usuarioOu(request.usuarioId()));

        // Contabilização automática: entregue só após o commit, nunca derruba a baixa.
        eventPublisher.publishEvent(new ContabilizacaoSolicitadaEvent(conta.getEmpresaId(), "CONTA_RECEBER_BAIXADA",
                baixa.getId(), request.valorBaixa(), dataBaixa,
                conta.getNumeroDocumento() != null && !conta.getNumeroDocumento().isBlank()
                        ? conta.getNumeroDocumento() : "Título #" + conta.getId()));

        recalcularTotais(conta);
        return mapComJurosMulta(conta);
    }

    /**
     * Estorna uma baixa já registrada — a linha original NUNCA é apagada nem tem seu
     * valor/data/forma de pagamento alterados (auditoria), só ganha {@code estornado=true}
     * (+ data/motivo do estorno) e deixa de contar pro saldo do título a partir daqui.
     * Gera a saída compensatória no {@code MovimentoCaixaBanco} (2026-09-06) — nunca apaga
     * o lançamento original do ledger, é lançamento novo. É o que destrava {@link #cancelar}
     * de um título que já tinha baixa registrada.
     */
    @Transactional
    public ContaReceberResponse estornarBaixa(Long id, Long baixaId, EstornarBaixaRequest request) {
        ContaReceber conta = buscarEntidadeParaAtualizar(id);
        BaixaContaReceber baixa = conta.getBaixas().stream()
                .filter(b -> b.getId().equals(baixaId))
                .findFirst()
                .orElseThrow(() -> NotFoundException.of("Baixa de conta a receber", baixaId));
        if (baixa.isEstornado()) {
            throw new ConflictException(FinanceiroErrorCode.BAIXA_JA_ESTORNADA);
        }

        baixa.setEstornado(true);
        baixa.setDataEstorno(LocalDate.now());
        baixa.setMotivoEstorno(request.motivo());

        // Estorno contábil: entregue só após o commit, nunca derruba o estorno da baixa.
        eventPublisher.publishEvent(new EstornoContabilSolicitadoEvent(conta.getEmpresaId(), "CONTA_RECEBER_BAIXADA",
                baixa.getId(), request.motivo()));

        if (baixa.getContaBancariaId() != null) {
            movimentoService.registrar(baixa.getContaBancariaId(), TipoMovimentoCaixa.SAIDA, OrigemMovimentoCaixa.ESTORNO_BAIXA_RECEBER,
                    baixa.getId(), baixa.getValorBaixa(), LocalDate.now(),
                    "Estorno da baixa #" + baixa.getId() + " do título #" + conta.getId(), baixa.getUsuarioId());
        }

        recalcularTotais(conta);
        return mapComJurosMulta(conta);
    }

    @Transactional
    public ContaReceberResponse cancelar(Long id, CancelarTituloRequest request) {
        ContaReceber conta = buscarEntidadeParaAtualizar(id);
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

    /**
     * Compensação de {@link #gerarDeVenda}, chamada pela saga orquestrada do
     * {@code vendas-service} (ver {@code common.saga.SagaOrchestrator}/
     * {@code VendaService#confirmar}) quando um passo POSTERIOR à geração das contas a
     * receber falha. <b>Idempotente e tolerante</b> — se a venda nunca gerou contas
     * (nenhuma linha encontrada) ou algumas já têm baixa/estão renegociadas (não deveriam,
     * já que são recém-criadas, mas nunca é seguro assumir isso numa rotina de
     * compensação), o método segue adiante sem lançar exceção: cancela o que PODE cancelar
     * e devolve quantos títulos foram de fato cancelados — best-effort, mesmo espírito do
     * lado da compensação em {@code SagaOrchestrator#compensarEmOrdemReversa}.
     */
    @Transactional
    public int estornarPorVenda(Long vendaId) {
        List<ContaReceber> contas = titulosDaVenda(vendaId);
        int canceladas = 0;
        for (ContaReceber conta : contas) {
            boolean cancelavel = conta.getSituacao() != SituacaoTitulo.CANCELADA
                    && conta.getSituacao() != SituacaoTitulo.RENEGOCIADA
                    && conta.getBaixas().stream().noneMatch(b -> !b.isEstornado());
            if (cancelavel) {
                conta.setSituacao(SituacaoTitulo.CANCELADA);
                conta.setMotivoEncerramento("Compensação de saga — falha ao confirmar a venda #" + vendaId + " no vendas-service");
                canceladas++;
            }
        }
        return canceladas;
    }

    /**
     * Cancela os títulos de uma venda que está sendo CANCELADA pelo comprador/lojista (não é compensação de saga):
     * diferente de {@link #estornarPorVenda}, é estrito — se algum título tem baixa ativa ou foi renegociado, nada é
     * cancelado e a operação falha (409), porque cancelar a venda deixando dinheiro recebido seria inconsistente.
     * Idempotente: títulos já cancelados são ignorados.
     */
    @Transactional
    public int cancelarPorVenda(Long vendaId) {
        String motivo = "Venda #" + vendaId + " cancelada no vendas-service";
        // uma transação só: se o ST recusar (baixa), os demais também voltam
        return cancelarEstrito(OrigemContaReceber.VENDA, vendaId, motivo)
                + cancelarEstrito(OrigemContaReceber.VENDA_ST, vendaId, motivo);
    }

    /** Título complementar do ICMS-ST da NF-e, com o vencimento da primeira parcela da venda. Idempotente. */
    @Transactional
    public ContaReceberResponse lancarIcmsSt(Long vendaId, br.com.cactusdigital.erp.financeiro.dto.IcmsStVendaRequest request) {
        for (ContaReceber existente : repository.findByOrigemTipoAndOrigemId(OrigemContaReceber.VENDA_ST, vendaId)) {
            if (existente.getSituacao() != SituacaoTitulo.CANCELADA) {
                return mapComJurosMulta(existente);
            }
        }
        java.time.LocalDate hoje = java.time.LocalDate.now(java.time.ZoneId.of("America/Sao_Paulo"));
        java.time.LocalDate vencimento = repository.findByOrigemTipoAndOrigemId(OrigemContaReceber.VENDA, vendaId).stream()
                .map(ContaReceber::getDataVencimento)
                .min(java.util.Comparator.naturalOrder())
                .filter(data -> data.isAfter(hoje))
                .orElse(hoje);
        ContaReceber conta = ContaReceber.builder()
                .empresaId(request.empresaId())
                .clienteId(request.clienteId())
                .origemTipo(OrigemContaReceber.VENDA_ST)
                .origemId(vendaId)
                .numeroDocumento("Venda #" + vendaId + " - ICMS-ST")
                .descricao("ICMS-ST da venda #" + vendaId)
                .dataEmissao(hoje)
                .dataVencimento(vencimento)
                .valorOriginal(request.valor())
                .valorSaldo(request.valor())
                .build();
        return mapComJurosMulta(repository.save(conta));
    }

    /** NF-e cancelada: o ICMS-ST deixa de ser devido (409 se já recebido). */
    @Transactional
    public int cancelarIcmsSt(Long vendaId) {
        return cancelarEstrito(OrigemContaReceber.VENDA_ST, vendaId, "NF-e da venda #" + vendaId + " cancelada");
    }

    /**
     * Devolução por NF-e: os títulos da venda (parcelas e ST) passam a somar {@code novoValor}, abatendo das últimas
     * parcelas. Idempotente (valor absoluto, nunca aumenta). Se o excesso não couber nos títulos sem baixa, ou houver
     * renegociação, recusa sem alterar nada: o acerto é manual.
     */
    @Transactional
    public int reduzirPorVenda(Long vendaId, java.math.BigDecimal novoValor) {
        List<ContaReceber> contas = titulosDaVenda(vendaId).stream()
                .filter(c -> c.getSituacao() != SituacaoTitulo.CANCELADA)
                .sorted(java.util.Comparator.comparing(ContaReceber::getDataVencimento).reversed())
                .toList();
        if (contas.stream().anyMatch(c -> c.getSituacao() == SituacaoTitulo.RENEGOCIADA)) {
            throw new ConflictException(FinanceiroErrorCode.TITULO_JA_TEM_BAIXA_PARA_CANCELAR);
        }
        BigDecimal excesso = contas.stream().map(ContaReceber::getValorOriginal)
                .reduce(BigDecimal.ZERO, BigDecimal::add).subtract(novoValor);
        int alterados = 0;
        for (ContaReceber conta : contas) {
            if (excesso.signum() <= 0) {
                break;
            }
            if (conta.getBaixas().stream().anyMatch(b -> !b.isEstornado())) {
                continue;
            }
            BigDecimal abatido = excesso.min(conta.getValorOriginal());
            if (abatido.compareTo(conta.getValorOriginal()) == 0) {
                conta.setSituacao(SituacaoTitulo.CANCELADA);
                conta.setMotivoEncerramento("Devolução da venda #" + vendaId);
            } else {
                conta.setValorOriginal(conta.getValorOriginal().subtract(abatido));
                conta.setValorSaldo(conta.getValorOriginal());
            }
            excesso = excesso.subtract(abatido);
            alterados++;
        }
        if (excesso.signum() > 0) {
            throw new ConflictException(FinanceiroErrorCode.TITULO_JA_TEM_BAIXA_PARA_CANCELAR);
        }
        return alterados;
    }

    private List<ContaReceber> titulosDaVenda(Long vendaId) {
        List<ContaReceber> contas = new java.util.ArrayList<>(repository.findByOrigemTipoAndOrigemId(OrigemContaReceber.VENDA, vendaId));
        contas.addAll(repository.findByOrigemTipoAndOrigemId(OrigemContaReceber.VENDA_ST, vendaId));
        return contas;
    }

    /** Mesma regra estrita para o pedido da loja virtual cancelado ou devolvido. */
    @Transactional
    public int cancelarPorPedidoLoja(Long pedidoId) {
        return cancelarEstrito(OrigemContaReceber.PEDIDO_LOJA, pedidoId, "Pedido #" + pedidoId + " cancelado ou devolvido na loja virtual");
    }

    /**
     * Devolução parcial de pedido da loja: o título aberto passa a valer {@code novoValor} (nunca aumenta). Com baixa
     * ou renegociação, recusa: o acerto é manual. Devolve quantos títulos mudaram.
     */
    @Transactional
    public int reduzirPorPedidoLoja(Long pedidoId, java.math.BigDecimal novoValor) {
        int alterados = 0;
        for (ContaReceber conta : repository.findByOrigemTipoAndOrigemId(OrigemContaReceber.PEDIDO_LOJA, pedidoId)) {
            if (conta.getSituacao() == SituacaoTitulo.CANCELADA || conta.getValorOriginal().compareTo(novoValor) <= 0) {
                continue;
            }
            if (conta.getSituacao() == SituacaoTitulo.RENEGOCIADA
                    || conta.getBaixas().stream().anyMatch(b -> !b.isEstornado())) {
                throw new ConflictException(FinanceiroErrorCode.TITULO_JA_TEM_BAIXA_PARA_CANCELAR);
            }
            conta.setValorOriginal(novoValor);
            conta.setValorSaldo(novoValor);
            alterados++;
        }
        return alterados;
    }

    /**
     * Acerto do entregador: baixa o saldo do título do pedido na conta informada, que precisa ser da mesma empresa.
     * Título já quitado, cancelado ou renegociado não muda. Devolve quantos títulos foram baixados.
     */
    @Transactional
    public int receberPorPedidoLoja(Long pedidoId, Long contaBancariaId, LocalDate data) {
        // só os ids: uma entidade já carregada não seria relida pelo lock, e repetições concorrentes baixariam duas vezes
        List<Long> ids = repository.idsPorOrigem(OrigemContaReceber.PEDIDO_LOJA, pedidoId);
        if (ids.isEmpty()) {
            throw NotFoundException.of("Título do pedido da loja", pedidoId);
        }
        int baixados = 0;
        for (Long id : ids) {
            ContaReceber conta = buscarEntidadeParaAtualizar(id);
            if (conta.getSituacao() != SituacaoTitulo.ABERTA && conta.getSituacao() != SituacaoTitulo.PARCIAL) {
                continue;
            }
            if (!contaBancariaRepository.findById(contaBancariaId)
                    .map(c -> conta.getEmpresaId().equals(c.getEmpresaId())).orElse(false)) {
                throw NotFoundException.of("Conta bancária", contaBancariaId);
            }
            registrarBaixa(conta.getId(), new BaixaRequest(data, conta.getValorSaldo(), null, null, contaBancariaId,
                    null, null, "Acerto com o entregador", null));
            baixados++;
        }
        return baixados;
    }

    private int cancelarEstrito(OrigemContaReceber origem, Long origemId, String motivo) {
        List<ContaReceber> contas = repository.findByOrigemTipoAndOrigemId(origem, origemId);
        for (ContaReceber conta : contas) {
            if (conta.getSituacao() == SituacaoTitulo.RENEGOCIADA
                    || conta.getBaixas().stream().anyMatch(b -> !b.isEstornado())) {
                throw new ConflictException(FinanceiroErrorCode.TITULO_JA_TEM_BAIXA_PARA_CANCELAR);
            }
        }
        int canceladas = 0;
        for (ContaReceber conta : contas) {
            if (conta.getSituacao() != SituacaoTitulo.CANCELADA) {
                conta.setSituacao(SituacaoTitulo.CANCELADA);
                conta.setMotivoEncerramento(motivo);
                canceladas++;
            }
        }
        return canceladas;
    }

    /**
     * Substitui o saldo em aberto do título original por N título(s) novo(s)
     * ({@code origemTipo=RENEGOCIACAO}) — fecha o gap contra {@code FIN_STATUS_PARCELA}
     * do fenix.sql ("05 = Renegociado"). Só permitido com saldo em aberto
     * ({@code ABERTA}/{@code PARCIAL}) e soma das novas parcelas batendo exatamente com
     * {@code valorSaldo} do original. Título original vira {@code RENEGOCIADA} — terminal,
     * sem baixa/cancelamento possível depois (ver {@link #exigirTituloBaixavel}/{@link #cancelar}).
     */
    @Transactional
    public ContaReceberResponse renegociar(Long id, RenegociarTituloRequest request) {
        ContaReceber original = buscarEntidadeParaAtualizar(id);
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
            ContaReceber nova = ContaReceber.builder()
                    .empresaId(original.getEmpresaId())
                    .clienteId(original.getClienteId())
                    .origemTipo(OrigemContaReceber.RENEGOCIACAO)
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
    private static List<ParcelaVendaRequest> emCentavos(List<ParcelaVendaRequest> parcelas) {
        List<BigDecimal> valores = Moeda.arredondar(parcelas.stream().map(ParcelaVendaRequest::valor).toList());
        return java.util.stream.IntStream.range(0, parcelas.size())
                .mapToObj(i -> new ParcelaVendaRequest(parcelas.get(i).numeroParcela(), parcelas.get(i).dataVencimento(), valores.get(i)))
                .toList();
    }

    private void exigirTituloBaixavel(ContaReceber conta) {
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

    /** Valida desconto por antecipação (só aceito até {@code descontoAte}) e que
     * baixa+desconto não ultrapasse o saldo — devolve o {@code valorDesconto} efetivo
     * (zero se o request não informou nenhum). */
    private BigDecimal valorDescontoValidado(ContaReceber conta, BaixaRequest request, LocalDate dataBaixa) {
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

    private String historicoBaixa(ContaReceber conta) {
        return "Recebimento título #" + conta.getId() + (conta.getNumeroDocumento() != null ? " (" + conta.getNumeroDocumento() + ")" : "");
    }

    private String numeroDocumentoParcela(String base, int numeroParcela, int totalParcelas) {
        if (base == null || base.isBlank()) {
            return "Parcela " + numeroParcela + "/" + totalParcelas;
        }
        return base + " - Parcela " + numeroParcela + "/" + totalParcelas;
    }

    /** Resolve {@code ConfiguracaoFinanceiroEmpresa} da empresa do título e decora a
     * resposta com juros/multa calculados — ver Javadoc de {@code FinanceiroMapper}. Usa o
     * override do próprio título quando presente, senão cai pro default da empresa. */
    private ContaReceberResponse mapComJurosMulta(ContaReceber conta) {
        BigDecimal percentualMulta = conta.getPercentualMultaAtraso() != null
                ? conta.getPercentualMultaAtraso() : configuracaoService.percentualMultaDaEmpresa(conta.getEmpresaId());
        BigDecimal percentualJurosDia = conta.getPercentualJurosDiaAtraso() != null
                ? conta.getPercentualJurosDiaAtraso() : configuracaoService.percentualJurosDiaDaEmpresa(conta.getEmpresaId());
        return mapper.toResponse(conta, percentualMulta, percentualJurosDia);
    }

    /** {@code valorPago}/{@code valorDesconto} = soma das baixas NÃO estornadas;
     * {@code situacao} nunca é mexida aqui se já {@code CANCELADA}/{@code RENEGOCIADA}
     * (são ações à parte, ver {@link #cancelar}/{@link #renegociar}). */
    private void recalcularTotais(ContaReceber conta) {
        BigDecimal valorPago = BigDecimal.ZERO;
        BigDecimal valorDescontoTotal = BigDecimal.ZERO;
        for (BaixaContaReceber baixa : conta.getBaixas()) {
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
    ContaReceber buscarEntidadeParaAtualizar(Long id) {
        return repository.buscarParaAtualizar(id).orElseThrow(() -> NotFoundException.of("Conta a receber", id));
    }

    ContaReceber buscarEntidade(Long id) {
        return repository.findById(id).orElseThrow(() -> NotFoundException.of("Conta a receber", id));
    }
}
