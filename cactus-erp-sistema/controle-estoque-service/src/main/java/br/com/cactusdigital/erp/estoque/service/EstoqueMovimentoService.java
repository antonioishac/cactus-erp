package br.com.cactusdigital.erp.estoque.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.estoque.dto.EstoqueMovimentoRequest;
import br.com.cactusdigital.erp.estoque.dto.EstoqueMovimentoResponse;
import br.com.cactusdigital.erp.estoque.entity.CamadaCustoFifo;
import br.com.cactusdigital.erp.estoque.entity.ConfiguracaoEstoqueEmpresa;
import br.com.cactusdigital.erp.estoque.entity.OrigemMovimentoEstoque;
import br.com.cactusdigital.erp.estoque.entity.Deposito;
import br.com.cactusdigital.erp.estoque.entity.DirecaoAjuste;
import br.com.cactusdigital.erp.estoque.entity.EstoqueMovimento;
import br.com.cactusdigital.erp.estoque.entity.Lote;
import br.com.cactusdigital.erp.estoque.entity.MetodoCusteio;
import br.com.cactusdigital.erp.estoque.entity.NumeroSerie;
import br.com.cactusdigital.erp.estoque.entity.SaldoEstoque;
import br.com.cactusdigital.erp.estoque.entity.SaldoEstoqueLote;
import br.com.cactusdigital.erp.estoque.entity.TipoMovimentoEstoque;
import br.com.cactusdigital.erp.estoque.exception.EstoqueErrorCode;
import br.com.cactusdigital.erp.estoque.mapper.EstoqueMapper;
import br.com.cactusdigital.erp.estoque.repository.CamadaCustoFifoRepository;
import br.com.cactusdigital.erp.estoque.repository.ConfiguracaoEstoqueEmpresaRepository;
import br.com.cactusdigital.erp.estoque.repository.EstoqueMovimentoRepository;
import br.com.cactusdigital.erp.estoque.repository.BloqueioEstoqueRepository;
import br.com.cactusdigital.erp.estoque.repository.LoteRepository;
import br.com.cactusdigital.erp.estoque.repository.NumeroSerieRepository;
import br.com.cactusdigital.erp.estoque.repository.SaldoEstoqueLoteRepository;
import br.com.cactusdigital.erp.estoque.repository.SaldoEstoqueRepository;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.LinkedHashMap;
import java.util.function.Supplier;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.ArrayList;
import java.time.LocalDate;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Dono exclusivo da escrita de {@link SaldoEstoque}/{@link SaldoEstoqueLote} — nenhum
 * outro service escreve saldo diretamente; toda mudança acontece dentro da mesma
 * transação que insere um {@link EstoqueMovimento} (ledger append-only, nunca
 * {@code UPDATE} direto de saldo "solto").
 * <p>
 * {@code quantidade} do request é sempre positiva (magnitude); o efeito no saldo
 * (soma/subtração) é derivado de {@code tipoMovimento} — e de {@code direcaoAjuste}
 * especificamente pra {@code AJUSTE}, que pode ir nos dois sentidos.
 */
@Service
@RequiredArgsConstructor
public class EstoqueMovimentoService {

    private static final Set<OrigemMovimentoEstoque> ORIGENS_IDEMPOTENTES = EnumSet.of(
            OrigemMovimentoEstoque.VENDA_ONLINE, OrigemMovimentoEstoque.ESTORNO_VENDA_ONLINE,
            OrigemMovimentoEstoque.PRODUCAO_CONSUMO, OrigemMovimentoEstoque.PRODUCAO_ENTRADA,
            OrigemMovimentoEstoque.ESTORNO_PRODUCAO_CONSUMO, OrigemMovimentoEstoque.ESTORNO_PRODUCAO_ENTRADA,
            OrigemMovimentoEstoque.DEVOLUCAO_NFE,
            OrigemMovimentoEstoque.PRODUCAO_COPRODUTO, OrigemMovimentoEstoque.ESTORNO_COPRODUTO,
            OrigemMovimentoEstoque.ORDEM_SERVICO, OrigemMovimentoEstoque.ESTORNO_ORDEM_SERVICO);

    private final EstoqueMovimentoRepository movimentoRepository;
    private final SaldoEstoqueRepository saldoRepository;
    private final SaldoEstoqueLoteRepository saldoLoteRepository;
    private final DepositoService depositoService;
    private final LoteRepository loteRepository;
    private final BloqueioEstoqueRepository bloqueioRepository;
    private final NumeroSerieRepository numeroSerieRepository;
    private final ConfiguracaoEstoqueEmpresaRepository configuracaoRepository;
    private final CamadaCustoFifoRepository camadaFifoRepository;
    private final ReservaEstoqueService reservaService;
    private final EstoqueMapper mapper;
    private final ControleProdutoService controleProdutoService;
    private final PlatformTransactionManager gerenciadorTransacao;
    private final MontagemVendaService montagemService;
    private final QuarentenaQualidadeService quarentenaService;
    private final EnderecoEstoqueService enderecoService;
    private final FechamentoEstoqueService fechamentoService;

    private static final Set<OrigemMovimentoEstoque> BAIXAS_DE_VENDA = EnumSet.of(
            OrigemMovimentoEstoque.VENDA, OrigemMovimentoEstoque.VENDA_PDV, OrigemMovimentoEstoque.VENDA_ONLINE,
            OrigemMovimentoEstoque.ORDEM_SERVICO);
    private static final Set<OrigemMovimentoEstoque> ESTORNOS_DE_VENDA = EnumSet.of(
            OrigemMovimentoEstoque.ESTORNO_VENDA, OrigemMovimentoEstoque.ESTORNO_VENDA_ONLINE,
            OrigemMovimentoEstoque.DEVOLUCAO_PDV, OrigemMovimentoEstoque.DEVOLUCAO_NFE,
            OrigemMovimentoEstoque.ESTORNO_ORDEM_SERVICO);

    @Transactional(readOnly = true)
    public Page<EstoqueMovimentoResponse> listarPorProdutoEDeposito(Long produtoId, Long depositoId, Pageable pageable) {
        return movimentoRepository.filtrar(produtoId, depositoId, EscopoEmpresa.restrita(), pageable).map(mapper::toResponse);
    }

    @Transactional(readOnly = true)
    public EstoqueMovimentoResponse buscarPorId(Long id) {
        EstoqueMovimento movimento = buscarEntidade(id);
        EscopoEmpresa.exigir(movimento.getDeposito());
        return mapper.toResponse(movimento);
    }

    /** Sem {@code @Transactional}: o cadastro é consultado antes de abrir a transação, para não segurar conexão. */
    public EstoqueMovimentoResponse registrar(EstoqueMovimentoRequest request, Long usuarioId) {
        Cadastro adiantado = adiantar(request);
        return new TransactionTemplate(gerenciadorTransacao)
                .execute(s -> aplicar(request, usuarioId, false, null, null, adiantado));
    }

    /**
     * @param aceitarSaldoNegativo {@code true} só para o que o PDV já fez: a venda aconteceu no balcão e não dá para
     *                             desfazê-la porque o saldo do ERP estava defasado. O movimento é lançado, o saldo
     *                             fica negativo e a observação registra a divergência para conferência.
     */
    @Transactional
    public EstoqueMovimentoResponse registrar(EstoqueMovimentoRequest request, Long usuarioId, boolean aceitarSaldoNegativo) {
        return registrar(request, usuarioId, aceitarSaldoNegativo, null);
    }

    /** @param chave identifica a mensagem do PDV, para a montagem não baixar os insumos duas vezes na reentrega. */
    @Transactional
    public EstoqueMovimentoResponse registrar(EstoqueMovimentoRequest request, Long usuarioId, boolean aceitarSaldoNegativo,
            String chave) {
        return registrar(request, usuarioId, aceitarSaldoNegativo, chave, null);
    }

    /**
     * @param itemVendaPdv item da venda no PDV (loja:dispositivo:item): a devolução usa a composição que aquele item
     *                     baixou, não a atual.
     */
    @Transactional
    public EstoqueMovimentoResponse registrar(EstoqueMovimentoRequest request, Long usuarioId, boolean aceitarSaldoNegativo,
            String chave, String itemVendaPdv) {
        return aplicar(request, usuarioId, aceitarSaldoNegativo, chave, itemVendaPdv, sobDemanda(request));
    }

    /** O que o lançamento pergunta ao cadastro-base sobre o produto. */
    private record Cadastro(Supplier<Void> ativo, Supplier<ControleProdutoService.Controle> controle) {
    }

    private Cadastro sobDemanda(EstoqueMovimentoRequest request) {
        return new Cadastro(() -> {
            controleProdutoService.exigirAtivos(java.util.List.of(request.produtoId()));
            return null;
        }, () -> controleProdutoService.consultar(request.produtoId()));
    }

    /** Faz já as consultas que o lançamento fará; a falha só é relançada no ponto em que a resposta seria usada. */
    private Cadastro adiantar(EstoqueMovimentoRequest request) {
        Cadastro cadastro = sobDemanda(request);
        if (request.tipoMovimento() == TipoMovimentoEstoque.AJUSTE && request.direcaoAjuste() == null) {
            return cadastro;
        }
        boolean manual = request.origemTipo() == OrigemMovimentoEstoque.AJUSTE_MANUAL;
        boolean entrada = sinalDoMovimento(request.tipoMovimento(), request.direcaoAjuste()) > 0;
        boolean consulta = manual || (entrada && (request.origemTipo() == OrigemMovimentoEstoque.COMPRA
                || request.origemTipo() == OrigemMovimentoEstoque.PRODUCAO_ENTRADA));
        return new Cadastro(manual && entrada ? obtido(cadastro.ativo()) : cadastro.ativo(),
                consulta ? obtido(cadastro.controle()) : cadastro.controle());
    }

    private static <T> Supplier<T> obtido(Supplier<T> consulta) {
        try {
            T valor = consulta.get();
            return () -> valor;
        } catch (RuntimeException falha) {
            return () -> {
                throw falha;
            };
        }
    }

    private EstoqueMovimentoResponse aplicar(EstoqueMovimentoRequest request, Long usuarioId, boolean aceitarSaldoNegativo,
            String chave, String itemVendaPdv, Cadastro cadastro) {
        if (request.tipoMovimento() == TipoMovimentoEstoque.AJUSTE && request.direcaoAjuste() == null) {
            throw new BusinessException(EstoqueErrorCode.AJUSTE_DIRECAO_OBRIGATORIA);
        }

        // Loja virtual e produção reenviam o mesmo lançamento quando não recebem a resposta: não pode baixar duas vezes.
        if (ORIGENS_IDEMPOTENTES.contains(request.origemTipo())) {
            var jaLancado = movimentoRepository.findFirstByOrigemTipoAndOrigemId(request.origemTipo(), request.origemId());
            if (jaLancado.isPresent()) {
                return mapper.toResponse(jaLancado.get());
            }
        }

        Deposito deposito = depositoService.buscarEntidade(request.depositoId());
        EscopoEmpresa.exigir(deposito);

        if (request.chaveIdempotencia() != null && !aplicarChave(request)) {
            return null;
        }

        int sentido = sinalDoMovimento(request.tipoMovimento(), request.direcaoAjuste());
        // entrada manual é lançamento novo; a saída manual segue livre para zerar o saldo que sobrou
        if (request.origemTipo() == OrigemMovimentoEstoque.AJUSTE_MANUAL && sentido > 0) {
            cadastro.ativo().get();
        }
        if ((BAIXAS_DE_VENDA.contains(request.origemTipo()) && sentido < 0)
                || (ESTORNOS_DE_VENDA.contains(request.origemTipo()) && sentido > 0)) {
            if (montagemService.jaBaixada(chave)) {
                return null;
            }
            Map<Long, BigDecimal> insumos = montagemService.insumos(deposito.getEmpresaId(), request.produtoId(),
                    request.quantidade(), request.origemTipo(), request.origemId(), itemVendaPdv);
            if (!insumos.isEmpty()) {
                return lancarInsumos(request, deposito, insumos, usuarioId, aceitarSaldoNegativo, chave, itemVendaPdv);
            }
            if (itemVendaPdv != null && sentido < 0) {
                // vendido sem composição: a devolução devolve o próprio produto, mesmo que ganhe ficha depois
                montagemService.anotar(request.origemTipo(), null, null, request.produtoId(), request.quantidade(),
                        request.produtoId(), request.quantidade(), itemVendaPdv);
            }
        }
        quarentenaService.antesDoMovimento(request, deposito);
        EstoqueMovimentoResponse movimento = lancar(request, deposito, usuarioId, aceitarSaldoNegativo, cadastro.controle());
        quarentenaService.depoisDoMovimento(request, deposito);
        return movimento;
    }

    /**
     * {@code false} quando não há o que lançar: chave já aplicada, ou desfazimento condicional de algo que nunca foi
     * aplicado. A chave desfeita é liberada para que o mesmo efeito possa ser aplicado de novo depois.
     */
    private boolean aplicarChave(EstoqueMovimentoRequest request) {
        if (movimentoRepository.registrarChave(request.chaveIdempotencia()) == 0) {
            return false;
        }
        if (request.chaveDesfeita() != null && movimentoRepository.apagarChave(request.chaveDesfeita()) == 0
                && Boolean.TRUE.equals(request.somenteSeAplicada())) {
            movimentoRepository.apagarChave(request.chaveIdempotencia());
            return false;
        }
        return true;
    }

    /** O produto montado não se movimenta; devolve o primeiro lançamento de insumo. */
    private EstoqueMovimentoResponse lancarInsumos(EstoqueMovimentoRequest request, Deposito deposito,
            Map<Long, BigDecimal> insumos, Long usuarioId, boolean aceitarSaldoNegativo, String chave,
            String itemVendaPdv) {
        int sentido = sinalDoMovimento(request.tipoMovimento(), request.direcaoAjuste());
        if (request.reservaTipo() != null && request.reservaOrigemId() != null) {
            saldoRepository.buscarParaAtualizar(request.produtoId(), deposito.getId()).ifPresent(saldo -> {
                if (sentido < 0) {
                    reservaService.consumir(saldo, request.reservaTipo(), request.reservaOrigemId(), request.quantidade());
                } else {
                    reservaService.restaurar(saldo, request.reservaTipo(), request.reservaOrigemId(), request.quantidade());
                }
                saldoRepository.save(saldo);
            });
        }
        String observacao = (request.observacao() == null ? "" : request.observacao() + " | ")
                + "Insumo do produto #" + request.produtoId();
        String texto = observacao.length() <= 250 ? observacao : observacao.substring(0, 250);
        BigDecimal sinalBaixa = BigDecimal.valueOf(-sentido);
        EstoqueMovimentoResponse primeiro = null;
        for (var insumo : insumos.entrySet()) {
            // custo nulo: o do request é o preço de venda do produto, não o custo do insumo
            var doInsumo = new EstoqueMovimentoRequest(insumo.getKey(), deposito.getId(), null, null,
                    request.tipoMovimento(), request.direcaoAjuste(), insumo.getValue(), null,
                    request.origemTipo(), request.origemId(), null, texto);
            EstoqueMovimentoResponse movimento;
            try {
                movimento = lancar(doInsumo, deposito, usuarioId, aceitarSaldoNegativo, sobDemanda(doInsumo).controle());
            } catch (BusinessException falha) {
                if (falha.getErrorCode() != EstoqueErrorCode.SALDO_INSUFICIENTE) {
                    throw falha;
                }
                throw new BusinessException(EstoqueErrorCode.SALDO_INSUFICIENTE, "Falta insumo para montar "
                        + controleProdutoService.nome(request.produtoId()) + ". Insumo " + falha.getMessage()
                        + ", necessário " + insumo.getValue().stripTrailingZeros().toPlainString());
            }
            montagemService.anotar(request.origemTipo(), request.origemId(), chave, request.produtoId(),
                    request.quantidade().multiply(sinalBaixa), insumo.getKey(), insumo.getValue().multiply(sinalBaixa),
                    itemVendaPdv);
            if (primeiro == null) {
                primeiro = movimento;
            }
        }
        return primeiro;
    }

    private EstoqueMovimentoResponse lancar(EstoqueMovimentoRequest request, Deposito deposito, Long usuarioId,
            boolean aceitarSaldoNegativo,
            Supplier<ControleProdutoService.Controle> consulta) {
        Lote lote = buscarLoteOpcional(request.loteId());
        NumeroSerie numeroSerie = buscarNumeroSerieOpcional(request.numeroSerieId());

        fechamentoService.exigirEstornoAberto(deposito.getEmpresaId(), request.origemTipo(), request.origemId());
        exigirControles(request, lote, numeroSerie, consulta);

        SaldoEstoque saldo = buscarOuCriarSaldo(request.produtoId(), deposito);
        BigDecimal quantidadeAnterior = saldo.getQuantidade();

        int sinal = sinalDoMovimento(request.tipoMovimento(), request.direcaoAjuste());
        BigDecimal delta = request.quantidade().multiply(BigDecimal.valueOf(sinal));
        BigDecimal quantidadeNova = quantidadeAnterior.add(delta);

        if (request.reservaTipo() != null && request.reservaOrigemId() != null) {
            if (sinal < 0) {
                reservaService.consumir(saldo, request.reservaTipo(), request.reservaOrigemId(), request.quantidade());
            } else {
                reservaService.restaurar(saldo, request.reservaTipo(), request.reservaOrigemId(), request.quantidade());
            }
        }

        boolean ficouNegativo = quantidadeNova.signum() < 0;
        if (ficouNegativo && !aceitarSaldoNegativo) {
            throw new BusinessException(EstoqueErrorCode.SALDO_INSUFICIENTE, controleProdutoService.nome(request.produtoId())
                    + ": saldo insuficiente (físico " + quantidadeAnterior.stripTrailingZeros().toPlainString() + ")");
        }
        if (!aceitarSaldoNegativo && respeitaReserva(request) && comprometido(saldo).signum() > 0
                && quantidadeNova.compareTo(comprometido(saldo)) < 0) {
            throw new BusinessException(EstoqueErrorCode.SALDO_INSUFICIENTE,
                    controleProdutoService.nome(request.produtoId()) + ": saldo disponível insuficiente, físico " + quantidadeAnterior.stripTrailingZeros().toPlainString()
                            + ", reservado " + saldo.getQuantidadeReservada().stripTrailingZeros().toPlainString()
                            + ", bloqueado " + saldo.getQuantidadeBloqueada().stripTrailingZeros().toPlainString());
        }

        if (lote != null && sinal < 0 && !aceitarSaldoNegativo) {
            exigirSaldoNoLote(request, deposito, lote);
        }
        verificarAprovacaoSeNecessario(request, deposito, saldo);

        MetodoCusteio metodoCusteio = metodoCusteioDaEmpresa(deposito.getEmpresaId());
        // TRANSFERENCIA_ENTRADA conta como entrada pra fins de custeio — é valor chegando
        // no depósito, igual uma compra; sem isso o depósito destino ficaria com custo
        // médio ponderado zerado depois de receber transferência (achado testando).
        boolean isEntrada = request.tipoMovimento() == TipoMovimentoEstoque.ENTRADA
                || request.tipoMovimento() == TipoMovimentoEstoque.TRANSFERENCIA_ENTRADA;

        // custoUnitario efetivo do movimento: o informado (ENTRADA/TRANSFERENCIA_ENTRADA)
        // ou, pros demais tipos, a base de valorização real — camadas FIFO consumidas em
        // ordem (se a empresa usa FIFO) ou o custo médio ponderado vigente (default) — é
        // o que relatórios (curva ABC) usam pra saber "quanto valia" toda saída/ajuste/
        // perda, não só as entradas.
        BigDecimal custoUnitarioEfetivo = request.custoUnitario();
        if (isEntrada && request.custoUnitario() != null) {
            saldo.setCustoMedioPonderado(recalcularCustoMedioPonderado(saldo, quantidadeAnterior, request.quantidade(), request.custoUnitario(), quantidadeNova));
        } else if (isEntrada) {
            // estorno sem custo informado: volta pelo custo médio, sem consumir camadas FIFO
            custoUnitarioEfetivo = saldo.getCustoMedioPonderado();
        } else if (custoUnitarioEfetivo == null) {
            custoUnitarioEfetivo = metodoCusteio == MetodoCusteio.FIFO
                    ? consumirCamadasFifo(request.produtoId(), deposito, request.quantidade(), saldo.getCustoMedioPonderado())
                    : saldo.getCustoMedioPonderado();
        }
        saldo.setQuantidade(quantidadeNova);
        saldo.setDataUltimaMovimentacao(Instant.now());
        saldoRepository.save(saldo);
        if (sinal < 0) {
            enderecoService.ajustarAoSaldo(saldo);
        }

        // Um lançamento por lote: a saída sem lote pode consumir vários.
        EstoqueMovimento primeiro = null;
        BigDecimal anterior = quantidadeAnterior;
        for (Fatia fatia : distribuirPorLote(request, deposito, lote, sinal, quantidadeAnterior)) {
            BigDecimal deltaFatia = fatia.quantidade().multiply(BigDecimal.valueOf(sinal));
            if (fatia.lote() != null) {
                atualizarSaldoLote(request.produtoId(), deposito, fatia.lote(), deltaFatia);
            }

            EstoqueMovimento movimento = movimentoRepository.save(EstoqueMovimento.builder()
                    .produtoId(request.produtoId())
                    .deposito(deposito)
                    .lote(fatia.lote())
                    .numeroSerie(numeroSerie)
                    .tipoMovimento(request.tipoMovimento())
                    .direcaoAjuste(request.direcaoAjuste())
                    .quantidade(fatia.quantidade())
                    .quantidadeAnterior(anterior)
                    .quantidadeNova(anterior.add(deltaFatia))
                    .custoUnitario(custoUnitarioEfetivo)
                    .origemTipo(request.origemTipo())
                    .origemId(request.origemId())
                    .usuarioId(usuarioId)
                    .aprovadorId(request.aprovadorId())
                    .observacao(ficouNegativo ? marcarDivergencia(request.observacao(), quantidadeAnterior) : request.observacao())
                    .dataMovimento(Instant.now())
                    .build());
            anterior = anterior.add(deltaFatia);

            if (isEntrada && metodoCusteio == MetodoCusteio.FIFO && custoUnitarioEfetivo != null) {
                criarCamadaFifo(request.produtoId(), deposito, fatia.lote(), fatia.quantidade(), custoUnitarioEfetivo, movimento);
            }
            if (primeiro == null) {
                primeiro = movimento;
            }
        }

        return mapper.toResponse(primeiro);
    }

    /**
     * Só cobra o que o usuário informa nas telas (lançamento manual e recebimento de compra). Venda, PDV, produção,
     * XML de fornecedor, estornos e inventário nunca são bloqueados: a saída sem lote baixa por FEFO.
     */
    private void exigirControles(EstoqueMovimentoRequest request, Lote lote, NumeroSerie numeroSerie,
            Supplier<ControleProdutoService.Controle> consulta) {
        boolean manual = request.origemTipo() == OrigemMovimentoEstoque.AJUSTE_MANUAL;
        if (!manual && request.origemTipo() != OrigemMovimentoEstoque.COMPRA
                && request.origemTipo() != OrigemMovimentoEstoque.PRODUCAO_ENTRADA) {
            return;
        }
        boolean entrada = sinalDoMovimento(request.tipoMovimento(), request.direcaoAjuste()) > 0;
        if (!manual && !entrada) {
            return;
        }
        ControleProdutoService.Controle controle;
        try {
            controle = consulta.get();
        } catch (org.springframework.web.client.HttpClientErrorException.NotFound e) {
            if (entrada) {
                throw new BusinessException(br.com.cactusdigital.erp.common.exception.ErroComumCode.PRODUTO_INATIVO);
            }
            return; // produto excluído: a saída manual zera o saldo que sobrou
        }
        if (entrada && (controle.controlaLote() || controle.controlaValidade()) && lote == null) {
            throw new BusinessException(EstoqueErrorCode.LOTE_OBRIGATORIO);
        }
        if (entrada && controle.controlaValidade() && lote.getDataValidade() == null) {
            throw new BusinessException(EstoqueErrorCode.VALIDADE_OBRIGATORIA);
        }
        if (manual && controle.controlaSerie()
                && (numeroSerie == null || request.quantidade().compareTo(BigDecimal.ONE) != 0)) {
            throw new BusinessException(EstoqueErrorCode.NUMERO_SERIE_OBRIGATORIO);
        }
    }

    private record Fatia(Lote lote, BigDecimal quantidade) {
    }

    /**
     * Lote informado vale como veio. Sem lote: a saída consome por FEFO; o estorno e o recebimento de transferência
     * devolvem aos lotes que a mesma origem baixou. O que não couber em lote nenhum segue sem lote.
     */
    private List<Fatia> distribuirPorLote(EstoqueMovimentoRequest request, Deposito deposito, Lote lote, int sinal,
            BigDecimal saldoAnterior) {
        Map<Lote, BigDecimal> disponivel = new LinkedHashMap<>();
        // falta apurada em inventário sai primeiro do que não está em lote nenhum: os lotes têm linha própria
        BigDecimal primeiroSemLote = BigDecimal.ZERO;
        if (lote == null && sinal < 0 && request.origemTipo() == OrigemMovimentoEstoque.INVENTARIO) {
            BigDecimal semLote = saldoAnterior;
            for (SaldoEstoqueLote saldoLote : saldoLoteRepository.buscarFefoParaBaixa(request.produtoId(), deposito.getId())) {
                disponivel.put(saldoLote.getLote(), saldoLote.getQuantidade());
                semLote = semLote.subtract(saldoLote.getQuantidade());
            }
            primeiroSemLote = semLote.max(BigDecimal.ZERO).min(request.quantidade());
        } else if (lote == null && sinal < 0) {
            boolean venda = request.origemTipo() == OrigemMovimentoEstoque.VENDA
                    || request.origemTipo() == OrigemMovimentoEstoque.VENDA_ONLINE;
            Map<Long, BigDecimal> retido = bloqueioRepository.retidoPorLote(request.produtoId(), deposito.getId()).stream()
                    .collect(Collectors.toMap(l -> (Long) l[0], l -> (BigDecimal) l[1]));
            for (SaldoEstoqueLote saldoLote : saldoLoteRepository.buscarFefoParaBaixa(request.produtoId(), deposito.getId())) {
                LocalDate validade = saldoLote.getLote().getDataValidade();
                // venda da retaguarda e da loja não escolhe lote vencido
                if (!venda || validade == null || !validade.isBefore(LocalDate.now())) {
                    disponivel.put(saldoLote.getLote(), saldoLote.getQuantidade()
                            .subtract(retido.getOrDefault(saldoLote.getLote().getId(), BigDecimal.ZERO)));
                }
            }
        } else if (lote == null && request.origemId() != null) {
            OrigemMovimentoEstoque origemSaida = switch (request.origemTipo()) {
                case ESTORNO_VENDA -> OrigemMovimentoEstoque.VENDA;
                case ESTORNO_VENDA_ONLINE -> OrigemMovimentoEstoque.VENDA_ONLINE;
                case TRANSFERENCIA -> OrigemMovimentoEstoque.TRANSFERENCIA;
                case CONSIGNACAO_RETORNO -> OrigemMovimentoEstoque.CONSIGNACAO_REMESSA;
                default -> null;
            };
            if (origemSaida != null) {
                boolean outroDeposito = origemSaida == OrigemMovimentoEstoque.TRANSFERENCIA;
                for (EstoqueMovimento anterior : movimentoRepository.findByProdutoIdAndOrigemTipoInAndOrigemIdAndLoteIsNotNull(
                        request.produtoId(), EnumSet.of(origemSaida, request.origemTipo()), request.origemId())) {
                    if (outroDeposito || anterior.getDeposito().getId().equals(deposito.getId())) {
                        BigDecimal baixado = sinalDoMovimento(anterior.getTipoMovimento(), anterior.getDirecaoAjuste()) < 0
                                ? anterior.getQuantidade() : anterior.getQuantidade().negate();
                        disponivel.merge(anterior.getLote(), baixado, BigDecimal::add);
                    }
                }
            }
        }

        List<Fatia> fatias = new ArrayList<>();
        BigDecimal restante = request.quantidade().subtract(primeiroSemLote);
        if (primeiroSemLote.signum() > 0) {
            fatias.add(new Fatia(null, primeiroSemLote));
        }
        for (var item : disponivel.entrySet()) {
            BigDecimal parte = item.getValue().min(restante);
            if (parte.signum() > 0) {
                fatias.add(new Fatia(item.getKey(), parte));
                restante = restante.subtract(parte);
            }
        }
        if (restante.signum() > 0) {
            fatias.add(new Fatia(lote, restante));
        }
        return fatias;
    }

    /** Lote escolhido pelo usuário não fica negativo; transferência também não leva o que está bloqueado no lote. */
    private void exigirSaldoNoLote(EstoqueMovimentoRequest request, Deposito deposito, Lote lote) {
        OrigemMovimentoEstoque origem = request.origemTipo();
        if (origem != OrigemMovimentoEstoque.TRANSFERENCIA && origem != OrigemMovimentoEstoque.INVENTARIO
                && origem != OrigemMovimentoEstoque.AJUSTE_MANUAL) {
            return;
        }
        BigDecimal disponivel = saldoLoteRepository
                .findByProdutoIdAndDepositoIdAndLoteId(request.produtoId(), deposito.getId(), lote.getId())
                .map(SaldoEstoqueLote::getQuantidade).orElse(BigDecimal.ZERO);
        if (origem == OrigemMovimentoEstoque.TRANSFERENCIA) {
            for (Object[] retido : bloqueioRepository.retidoPorLote(request.produtoId(), deposito.getId())) {
                if (lote.getId().equals(retido[0])) {
                    disponivel = disponivel.subtract((BigDecimal) retido[1]);
                }
            }
        }
        if (request.quantidade().compareTo(disponivel) > 0) {
            throw new BusinessException(EstoqueErrorCode.SALDO_INSUFICIENTE, controleProdutoService.nome(request.produtoId())
                    + ": saldo insuficiente no lote " + lote.getCodigo() + ": disponível " + disponivel.stripTrailingZeros().toPlainString()
                    + (origem == OrigemMovimentoEstoque.INVENTARIO ? ". O lote mudou depois da contagem: conte de novo" : ""));
        }
    }

    private static BigDecimal comprometido(SaldoEstoque saldo) {
        return saldo.getQuantidadeReservada().add(saldo.getQuantidadeBloqueada());
    }

    /** Saída nova não invade a reserva de outros; perda, ajuste e estorno refletem o que já aconteceu. */
    private static boolean respeitaReserva(EstoqueMovimentoRequest request) {
        return (request.tipoMovimento() == TipoMovimentoEstoque.SAIDA
                || request.tipoMovimento() == TipoMovimentoEstoque.TRANSFERENCIA_SAIDA)
                && !request.origemTipo().name().startsWith("ESTORNO_");
    }

    private static String marcarDivergencia(String observacao, BigDecimal saldoAnterior) {
        String aviso = "DIVERGÊNCIA: saída do PDV acima do saldo do ERP (saldo era " + saldoAnterior.stripTrailingZeros().toPlainString() + ") — conferir entradas pendentes.";
        String texto = observacao == null || observacao.isBlank() ? aviso : observacao + " | " + aviso;
        return texto.length() <= 250 ? texto : texto.substring(0, 250);
    }

    private MetodoCusteio metodoCusteioDaEmpresa(Long empresaId) {
        return configuracaoRepository.findByEmpresaId(empresaId)
                .map(ConfiguracaoEstoqueEmpresa::getMetodoCusteio)
                .orElse(MetodoCusteio.MEDIA_PONDERADA);
    }

    private void criarCamadaFifo(Long produtoId, Deposito deposito, Lote lote, BigDecimal quantidade, BigDecimal custoUnitario, EstoqueMovimento movimentoEntrada) {
        CamadaCustoFifo camada = CamadaCustoFifo.builder()
                .produtoId(produtoId)
                .deposito(deposito)
                .lote(lote)
                .quantidadeRestante(quantidade)
                .custoUnitario(custoUnitario)
                .dataEntrada(Instant.now())
                .movimentoEntrada(movimentoEntrada)
                .build();
        camadaFifoRepository.save(camada);
    }

    /** Consome camadas mais antigas primeiro até cobrir {@code quantidadeNecessaria}; devolve
     * o custo médio das camadas realmente consumidas, ou {@code custoFallback} se não
     * houver camada nenhuma (produto nunca teve ENTRADA registrada sob FIFO). */
    private BigDecimal consumirCamadasFifo(Long produtoId, Deposito deposito, BigDecimal quantidadeNecessaria, BigDecimal custoFallback) {
        List<CamadaCustoFifo> camadas = camadaFifoRepository
                .findByProdutoIdAndDepositoIdAndQuantidadeRestanteGreaterThanOrderByDataEntradaAsc(produtoId, deposito.getId(), BigDecimal.ZERO);

        BigDecimal restante = quantidadeNecessaria;
        BigDecimal valorConsumido = BigDecimal.ZERO;
        for (CamadaCustoFifo camada : camadas) {
            if (restante.signum() <= 0) {
                break;
            }
            BigDecimal consumidaDestaCamada = camada.getQuantidadeRestante().min(restante);
            valorConsumido = valorConsumido.add(consumidaDestaCamada.multiply(camada.getCustoUnitario()));
            camada.setQuantidadeRestante(camada.getQuantidadeRestante().subtract(consumidaDestaCamada));
            restante = restante.subtract(consumidaDestaCamada);
        }
        BigDecimal quantidadeConsumida = quantidadeNecessaria.subtract(restante);
        return quantidadeConsumida.signum() > 0 ? valorConsumido.divide(quantidadeConsumida, 6, RoundingMode.HALF_UP) : custoFallback;
    }

    private void verificarAprovacaoSeNecessario(EstoqueMovimentoRequest request, Deposito deposito, SaldoEstoque saldo) {
        boolean exigeAprovacaoPorTipo = request.tipoMovimento() == TipoMovimentoEstoque.AJUSTE
                || request.tipoMovimento() == TipoMovimentoEstoque.PERDA;
        if (!exigeAprovacaoPorTipo || request.aprovadorId() != null) {
            return;
        }
        configuracaoRepository.findByEmpresaId(deposito.getEmpresaId()).ifPresent(config -> {
            BigDecimal custoReferencia = request.custoUnitario() != null ? request.custoUnitario() : saldo.getCustoMedioPonderado();
            BigDecimal valorMovimento = request.quantidade().multiply(custoReferencia);
            if (valorMovimento.compareTo(config.getLimiteAprovacaoAjuste()) > 0) {
                throw new BusinessException(EstoqueErrorCode.APROVADOR_OBRIGATORIO);
            }
        });
    }

    private BigDecimal recalcularCustoMedioPonderado(
            SaldoEstoque saldo, BigDecimal quantidadeAnterior, BigDecimal quantidadeEntrada, BigDecimal custoUnitarioEntrada, BigDecimal quantidadeNova) {
        if (quantidadeAnterior.signum() <= 0) {
            return custoUnitarioEntrada;
        }
        BigDecimal valorAnterior = quantidadeAnterior.multiply(saldo.getCustoMedioPonderado());
        BigDecimal valorEntrada = quantidadeEntrada.multiply(custoUnitarioEntrada);
        return valorAnterior.add(valorEntrada).divide(quantidadeNova, 6, java.math.RoundingMode.HALF_UP);
    }

    private SaldoEstoque buscarOuCriarSaldo(Long produtoId, Deposito deposito) {
        return saldoRepository.buscarParaAtualizar(produtoId, deposito.getId())
                .orElseGet(() -> SaldoEstoque.builder()
                        .produtoId(produtoId)
                        .deposito(deposito)
                        .quantidade(BigDecimal.ZERO)
                        .quantidadeReservada(BigDecimal.ZERO)
                        .custoMedioPonderado(BigDecimal.ZERO)
                        .build());
    }

    private void atualizarSaldoLote(Long produtoId, Deposito deposito, Lote lote, BigDecimal delta) {
        SaldoEstoqueLote saldoLote = saldoLoteRepository.findByProdutoIdAndDepositoIdAndLoteId(produtoId, deposito.getId(), lote.getId())
                .orElseGet(() -> SaldoEstoqueLote.builder()
                        .produtoId(produtoId)
                        .deposito(deposito)
                        .lote(lote)
                        .quantidade(BigDecimal.ZERO)
                        .build());
        saldoLote.setQuantidade(saldoLote.getQuantidade().add(delta));
        saldoLoteRepository.save(saldoLote);
    }

    private int sinalDoMovimento(TipoMovimentoEstoque tipo, DirecaoAjuste direcaoAjuste) {
        return switch (tipo) {
            case ENTRADA, DEVOLUCAO, TRANSFERENCIA_ENTRADA -> 1;
            case SAIDA, PERDA, TRANSFERENCIA_SAIDA -> -1;
            case AJUSTE -> direcaoAjuste == DirecaoAjuste.ACRESCIMO ? 1 : -1;
        };
    }

    private Lote buscarLoteOpcional(Long loteId) {
        if (loteId == null) {
            return null;
        }
        return loteRepository.findById(loteId).orElseThrow(() -> NotFoundException.of("Lote", loteId));
    }

    private NumeroSerie buscarNumeroSerieOpcional(Long numeroSerieId) {
        if (numeroSerieId == null) {
            return null;
        }
        return numeroSerieRepository.findById(numeroSerieId).orElseThrow(() -> NotFoundException.of("Número de série", numeroSerieId));
    }

    EstoqueMovimento buscarEntidade(Long id) {
        return movimentoRepository.findById(id).orElseThrow(() -> NotFoundException.of("Movimento de estoque", id));
    }
}
