package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.loja.dto.IniciarPagamentoRequest;
import br.com.cactusdigital.erp.loja.dto.PagamentoResponse;
import br.com.cactusdigital.erp.loja.dto.ParcelamentoResponse;
import br.com.cactusdigital.erp.loja.entity.CartaoToken;
import br.com.cactusdigital.erp.loja.entity.FormaPagamentoLoja;
import br.com.cactusdigital.erp.loja.entity.Loja;
import br.com.cactusdigital.erp.loja.entity.LojaConfigPagamento;
import br.com.cactusdigital.erp.loja.entity.PagamentoPedido;
import br.com.cactusdigital.erp.loja.entity.Pedido;
import br.com.cactusdigital.erp.loja.entity.SituacaoPagamento;
import br.com.cactusdigital.erp.loja.entity.SituacaoPedido;
import br.com.cactusdigital.erp.loja.exception.LojaVirtualErrorCode;
import br.com.cactusdigital.erp.loja.gateway.GatewayPagamento;
import br.com.cactusdigital.erp.loja.gateway.GatewayPagamento.EventoPagamento;
import br.com.cactusdigital.erp.loja.gateway.GatewayPagamento.Resultado;
import br.com.cactusdigital.erp.loja.gateway.GatewaysPagamento;
import br.com.cactusdigital.erp.loja.gateway.ResultadoCobranca;
import br.com.cactusdigital.erp.loja.gateway.SimuladorGatewayPagamento;
import br.com.cactusdigital.erp.loja.gateway.SolicitacaoCobranca;
import br.com.cactusdigital.erp.loja.pagamento.cartao.Antifraude;
import br.com.cactusdigital.erp.loja.pagamento.cartao.Parcelamento;
import br.com.cactusdigital.erp.loja.pagamento.qr.QrCode;
import br.com.cactusdigital.erp.loja.pagamento.qr.QrCodeRenderer;
import br.com.cactusdigital.erp.loja.repository.CarrinhoRepository;
import br.com.cactusdigital.erp.loja.repository.LojaRepository;
import br.com.cactusdigital.erp.loja.repository.PagamentoPedidoRepository;
import br.com.cactusdigital.erp.loja.repository.PedidoRepository;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Checkout v2 — pagamento do pedido gerado por um carrinho (o token do carrinho é a credencial do comprador anônimo).
 * Serializa por {@code FOR UPDATE} no pedido, é idempotente (cabeçalho {@code Idempotency-Key} ou cobrança em aberto) e
 * cobre PIX (BR Code + QR + expiração), cartão tokenizado com parcelamento e antifraude, e boleto.
 * A conciliação por webhook está em {@link ConciliacaoPagamentoService}.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PagamentoService {

    @org.springframework.beans.factory.annotation.Autowired
    private PushService pushService;

    private static final ZoneId BRASIL = ZoneId.of("America/Sao_Paulo");

    private final CarrinhoRepository carrinhoRepository;
    private final PedidoRepository pedidoRepository;
    private final PagamentoPedidoRepository pagamentoRepository;
    private final LojaRepository lojaRepository;
    private final PedidoService pedidoService;
    private final GatewaysPagamento gateways;
    private final ConfigPagamentoService configService;
    private final CartaoTokenService tokenService;
    private final ConciliacaoPagamentoService conciliacao;
    private final ReembolsoGateway reembolsoGateway;
    private final PagamentoAssembler assembler;
    private final Environment ambiente;
    private final PlatformTransactionManager gerenciadorTransacao;

    @Value("${cactus.loja.pagamento.simulador.confirmacao-habilitada:true}")
    private boolean confirmacaoSimuladaHabilitada;

    private static final String RESERVA = "PENDENTE-";
    private static final Duration RESERVA_ABANDONADA = Duration.ofMinutes(2);
    private static final Duration ESPERA_MAXIMA = Duration.ofSeconds(30);

    /** Cobrança reservada no banco que ainda precisa ir ao gateway, já sem transação aberta. */
    private record Reserva(Long pagamentoId, SolicitacaoCobranca solicitacao, FormaPagamentoLoja forma, boolean analisar) {
    }

    /** Resposta pronta, reserva a cobrar, ou nenhum dos dois: outra requisição está cobrando agora. */
    private record Preparo(PagamentoResponse resposta, Reserva reserva) {
    }

    /**
     * Cria a cobrança (ou devolve a existente). Com {@code Idempotency-Key} repetida devolve sempre o mesmo pagamento;
     * sem ela, devolve a cobrança em aberto da mesma forma, se houver.
     * <p>
     * O gateway é chamado fora de transação (não prende conexão nem o lock do pedido): a primeira grava a cobrança como
     * reserva, a segunda grava o retorno. Falha do gateway apaga a reserva; requisições paralelas esperam o resultado.
     */
    public PagamentoResponse iniciar(String tokenCarrinho, String chaveIdempotencia, IniciarPagamentoRequest request) {
        Instant limite = Instant.now().plus(ESPERA_MAXIMA);
        Preparo preparo = transacao().execute(s -> preparar(tokenCarrinho, chaveIdempotencia, request));
        while (preparo.resposta() == null && preparo.reserva() == null) {
            if (Instant.now().isAfter(limite)) {
                throw new BusinessException(LojaVirtualErrorCode.PAGAMENTO_ESTADO_INVALIDO,
                        "O pagamento deste pedido ainda está sendo processado, tente novamente em instantes");
            }
            aguardar();
            preparo = transacao().execute(s -> preparar(tokenCarrinho, chaveIdempotencia, request));
        }
        if (preparo.resposta() != null) {
            return preparo.resposta();
        }
        Reserva reserva = preparo.reserva();
        ResultadoCobranca resultado;
        try {
            resultado = cobrar(reserva.solicitacao());
        } catch (RuntimeException falha) {
            transacao().executeWithoutResult(s -> pagamentoRepository.buscarParaAtualizarPorId(reserva.pagamentoId())
                    .filter(PagamentoService::reservado)
                    .ifPresent(pagamentoRepository::delete));
            throw falha;
        }
        PagamentoResponse resposta = transacao().execute(s -> concluir(tokenCarrinho, reserva, resultado));
        if (resposta == null) {
            // o pedido foi cancelado ou expirou enquanto o gateway respondia: o que já foi cobrado volta
            if (resultado.situacao() == ResultadoCobranca.Situacao.APROVADO) {
                gateways.ativo().reembolsar(resultado.referenciaExterna(), reserva.solicitacao().valor());
            }
            throw new BusinessException(LojaVirtualErrorCode.PEDIDO_SITUACAO_INVALIDA);
        }
        return resposta;
    }

    private Preparo preparar(String tokenCarrinho, String chaveIdempotencia, IniciarPagamentoRequest request) {
        Pedido pedido = pedidoDoCarrinho(tokenCarrinho, true);
        if (pedido.getSituacao() != SituacaoPedido.AGUARDANDO_PAGAMENTO) {
            throw new BusinessException(LojaVirtualErrorCode.PEDIDO_SITUACAO_INVALIDA);
        }
        String chave = chaveIdempotencia == null || chaveIdempotencia.isBlank() ? null : chaveIdempotencia.trim();
        if (chave != null && chave.length() > 80) {
            throw new BusinessException(LojaVirtualErrorCode.PAGAMENTO_CONFIG_INVALIDA, "Idempotency-Key com mais de 80 caracteres");
        }
        if (chave != null) {
            var repetido = pagamentoRepository.findFirstByPedidoIdAndChaveIdempotencia(pedido.getId(), chave);
            if (repetido.isPresent()) {
                if (!reservado(repetido.get())) {
                    return pronto(repetido.get(), pedido, tokenCarrinho);
                }
                if (!abandonado(repetido.get())) {
                    return new Preparo(null, null);
                }
                pagamentoRepository.delete(repetido.get());
                pagamentoRepository.flush();
            }
        }
        FormaPagamentoLoja forma = request != null && request.formaPagamento() != null
                ? request.formaPagamento() : pedido.getFormaPagamento();
        if (forma != null) {
            var ligadas = configService.da(pedido.getLojaId());
            boolean permitida = switch (forma) {
                case PIX -> ligadas.isPixAtivo();
                case CARTAO_CREDITO -> ligadas.isCartaoAtivo();
                case BOLETO -> ligadas.isBoletoAtivo();
                // na entrega o pedido sai confirmado no checkout; não há cobrança online
                case DINHEIRO, MAQUININHA -> false;
            };
            if (!permitida) {
                throw new BusinessException(LojaVirtualErrorCode.FORMA_PAGAMENTO_DESATIVADA);
            }
        }
        PagamentoPedido aberto = pagamentoRepository
                .findFirstByPedidoIdAndSituacaoInOrderByIdDesc(pedido.getId(), List.of(SituacaoPagamento.PENDENTE, SituacaoPagamento.EM_ANALISE))
                .orElse(null);
        if (aberto != null && reservado(aberto)) {
            if (!abandonado(aberto)) {
                return new Preparo(null, null);
            }
            aberto.transitar(SituacaoPagamento.CANCELADO);
            aberto = null;
        }
        if (aberto != null && aberto.getSituacao() == SituacaoPagamento.PENDENTE && aberto.getExpiraEm() != null
                && aberto.getExpiraEm().isBefore(Instant.now())) {
            // Vencido pelo relógio antes do job de expiração rodar: expira agora e gera uma nova cobrança.
            aberto.transitar(SituacaoPagamento.EXPIRADO);
            aberto = null;
        }
        if (aberto != null) {
            if (aberto.getFormaPagamento() == forma) {
                return pronto(aberto, pedido, tokenCarrinho);
            }
            // Trocou de forma (ex.: PIX → cartão): a anterior é cancelada quando a nova for criada.
            if (aberto.getSituacao() == SituacaoPagamento.EM_ANALISE) {
                throw new BusinessException(LojaVirtualErrorCode.PAGAMENTO_ESTADO_INVALIDO,
                        "Há um pagamento em análise para este pedido — aguarde a decisão da loja");
            }
        }

        Loja loja = lojaRepository.findById(pedido.getLojaId()).orElseThrow(() -> NotFoundException.of("Loja", pedido.getLojaId()));
        LojaConfigPagamento config = configService.da(loja.getId());
        return forma == FormaPagamentoLoja.CARTAO_CREDITO
                ? reservarCartao(tokenCarrinho, pedido, loja, config, request, chave)
                : reservarAvista(pedido, loja, config, forma, chave);
    }

    /** {@code null} quando o pedido deixou de aceitar pagamento enquanto o gateway respondia. */
    private PagamentoResponse concluir(String tokenCarrinho, Reserva reserva, ResultadoCobranca resultado) {
        Pedido pedido = pedidoDoCarrinho(tokenCarrinho, true);
        PagamentoPedido pagamento = pagamentoRepository.buscarParaAtualizarPorId(reserva.pagamentoId())
                .orElseThrow(() -> NotFoundException.of("Pagamento", reserva.pagamentoId()));
        boolean vigente = pagamento.getSituacao() == SituacaoPagamento.PENDENTE
                && pedido.getSituacao() == SituacaoPedido.AGUARDANDO_PAGAMENTO;
        pagamento.setReferenciaExterna(resultado.referenciaExterna());
        pagamento.setCodigoPagamento(resultado.codigoPagamento());
        if (!vigente) {
            if (pagamento.getSituacao() == SituacaoPagamento.PENDENTE) {
                pagamento.transitar(SituacaoPagamento.CANCELADO);
            }
            return null;
        }
        cancelarAnteriores(pedido.getId(), pagamento.getId());
        pedido.setFormaPagamento(reserva.forma());
        pedido.aplicarJuros(pagamento.getValorJuros());
        if (reserva.forma() == FormaPagamentoLoja.CARTAO_CREDITO) {
            switch (resultado.situacao()) {
                case RECUSADO -> {
                    pagamento.setMotivoRecusa(resultado.motivoRecusa());
                    pagamento.transitar(SituacaoPagamento.RECUSADO);
                    pushService.pagamento(pagamento);
                }
                case APROVADO -> {
                    if (reserva.analisar()) {
                        pagamento.transitar(SituacaoPagamento.EM_ANALISE);
                    } else {
                        pagamento.transitar(SituacaoPagamento.APROVADO);
                        pedidoService.confirmarPagamento(pedido.getId());
                    }
                }
                default -> { /* gateway assíncrono: o webhook conclui */ }
            }
        }
        return montar(pagamento, pedido, tokenCarrinho);
    }

    private void cancelarAnteriores(Long pedidoId, Long atualId) {
        pagamentoRepository.findByPedidoIdAndSituacao(pedidoId, SituacaoPagamento.PENDENTE).stream()
                .filter(p -> !p.getId().equals(atualId))
                .forEach(p -> p.transitar(SituacaoPagamento.CANCELADO));
    }

    private Preparo pronto(PagamentoPedido pagamento, Pedido pedido, String tokenCarrinho) {
        return new Preparo(montar(pagamento, pedido, tokenCarrinho), null);
    }

    private static boolean reservado(PagamentoPedido p) {
        return p.getSituacao() == SituacaoPagamento.PENDENTE && p.getReferenciaExterna().startsWith(RESERVA);
    }

    /** A requisição que reservou morreu antes de gravar o retorno do gateway. */
    private static boolean abandonado(PagamentoPedido p) {
        return p.getDataCriacao() != null && p.getDataCriacao().isBefore(Instant.now().minus(RESERVA_ABANDONADA));
    }

    private static void aguardar() {
        try {
            Thread.sleep(200);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BusinessException(LojaVirtualErrorCode.PAGAMENTO_GATEWAY_INDISPONIVEL);
        }
    }

    // READ_COMMITTED: depois do FOR UPDATE do pedido é preciso enxergar a cobrança que a requisição paralela acabou de
    // gravar; no REPEATABLE READ cliques simultâneos geravam várias cobranças do mesmo pedido.
    private TransactionTemplate transacao() {
        TransactionTemplate template = new TransactionTemplate(gerenciadorTransacao);
        template.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        return template;
    }

    @Transactional(readOnly = true)
    public PagamentoResponse consultar(String tokenCarrinho) {
        Pedido pedido = pedidoDoCarrinho(tokenCarrinho, false);
        PagamentoPedido pagamento = pagamentoRepository.findFirstByPedidoIdOrderByIdDesc(pedido.getId())
                .orElseThrow(() -> NotFoundException.of("Pagamento do pedido", pedido.getId()));
        return montar(pagamento, pedido, tokenCarrinho);
    }

    @Transactional(readOnly = true)
    public ParcelamentoResponse parcelamento(String tokenCarrinho) {
        Pedido pedido = pedidoDoCarrinho(tokenCarrinho, false);
        LojaConfigPagamento c = configService.da(pedido.getLojaId());
        var opcoes = Parcelamento.opcoes(pedido.getValorTotalSemJuros(), c.getParcelasMax(), c.getParcelasSemJuros(),
                c.getJurosMensalPercent(), c.getParcelaMinima()).stream()
                .map(o -> new ParcelamentoResponse.Opcao(o.parcelas(), o.valorParcela(), o.total(), o.juros(), o.semJuros()))
                .toList();
        return new ParcelamentoResponse(pedido.getValorTotalSemJuros(), opcoes);
    }

    /** PNG do QR Code do PIX em aberto/mais recente (para {@code <img>} e e-mail). */
    @Transactional(readOnly = true)
    public byte[] qrCodePng(String tokenCarrinho) {
        Pedido pedido = pedidoDoCarrinho(tokenCarrinho, false);
        PagamentoPedido p = pagamentoRepository.findFirstByPedidoIdOrderByIdDesc(pedido.getId())
                .filter(x -> x.getFormaPagamento() == FormaPagamentoLoja.PIX && x.getCodigoPagamento() != null)
                .orElseThrow(() -> new BusinessException(LojaVirtualErrorCode.PAGAMENTO_NAO_APLICAVEL));
        return QrCodeRenderer.png(QrCode.codificar(p.getCodigoPagamento()), 8);
    }

    /**
     * Só no provedor simulado e fora de produção: confirma o PIX/boleto em aberto como se o banco tivesse avisado, pelo
     * mesmo caminho do webhook (para demonstração e testes ponta a ponta sem banco).
     */
    public PagamentoResponse simularConfirmacao(String tokenCarrinho) {
        return reembolsoGateway.executar(() -> confirmarSimulado(tokenCarrinho));
    }

    private PagamentoResponse confirmarSimulado(String tokenCarrinho) {
        if (!confirmacaoSimuladaHabilitada || ambiente.acceptsProfiles(Profiles.of("prod"))) {
            throw new BusinessException(LojaVirtualErrorCode.PAGAMENTO_SIMULACAO_INDISPONIVEL);
        }
        Pedido pedido = pedidoDoCarrinho(tokenCarrinho, false);
        PagamentoPedido p = pagamentoRepository.findFirstByPedidoIdAndSituacao(pedido.getId(), SituacaoPagamento.PENDENTE)
                .filter(x -> SimuladorGatewayPagamento.NOME.equals(x.getGateway()))
                .orElseThrow(() -> new BusinessException(LojaVirtualErrorCode.PAGAMENTO_ESTADO_INVALIDO));
        conciliacao.aplicar(p.getGateway(), new EventoPagamento(p.getReferenciaExterna(), Resultado.APROVADO));
        return consultar(tokenCarrinho);
    }

    // ------------------------------------------------------------------ cobranças

    private Preparo reservarAvista(Pedido pedido, Loja loja, LojaConfigPagamento config, FormaPagamentoLoja forma, String chave) {
        Instant expira = forma == FormaPagamentoLoja.PIX
                ? Instant.now().plus(config.getPixExpiracaoMinutos(), ChronoUnit.MINUTES)
                : Instant.now().atZone(BRASIL).toLocalDate().plusDays(config.getBoletoVencimentoDias())
                        .atTime(LocalTime.of(23, 59, 59)).atZone(BRASIL).toInstant();
        var valor = pedido.getValorTotalSemJuros();
        var solicitacao = new SolicitacaoCobranca(pedido.getId(), forma, valor, 1, null, null, null, expira,
                loja.getNome(), pedido.getClienteLoja().getEmail());
        PagamentoPedido pagamento = pagamentoRepository.save(PagamentoPedido.builder()
                .pedidoId(pedido.getId())
                .gateway(gateways.ativo().nome())
                .referenciaExterna(RESERVA + UUID.randomUUID())
                .formaPagamento(forma)
                .valor(valor)
                .expiraEm(expira)
                .chaveIdempotencia(chave)
                .build());
        return new Preparo(null, new Reserva(pagamento.getId(), solicitacao, forma, false));
    }

    private Preparo reservarCartao(String tokenCarrinho, Pedido pedido, Loja loja, LojaConfigPagamento config,
            IniciarPagamentoRequest request, String chave) {
        if (request == null || request.cartaoToken() == null || request.cartaoToken().isBlank()) {
            throw new BusinessException(LojaVirtualErrorCode.PAGAMENTO_CARTAO_TOKEN_INVALIDO, "Informe o cartão (cartaoToken)");
        }
        CartaoToken cartao = tokenService.exigirValido(request.cartaoToken());
        int parcelas = request.parcelas() == null ? 1 : request.parcelas();
        var opcao = Parcelamento.opcoes(pedido.getValorTotalSemJuros(), config.getParcelasMax(), config.getParcelasSemJuros(),
                config.getJurosMensalPercent(), config.getParcelaMinima()).stream()
                .filter(o -> o.parcelas() == parcelas).findFirst()
                .orElseThrow(() -> new BusinessException(LojaVirtualErrorCode.PAGAMENTO_PARCELAS_INVALIDAS));

        long recusas = pagamentoRepository.recusasRecentesDoPedido(pedido.getId(), Instant.now().minus(10, ChronoUnit.MINUTES));
        var avaliacao = Antifraude.avaliar(new Antifraude.Contexto(opcao.total(), config.getAntifraudeValorAnalise(),
                config.getAntifraudeValorRecusa(), pedido.getClienteLoja().getEmail(), pedido.getClienteLoja().getCpf(),
                parcelas, recusas));

        PagamentoPedido pagamento = PagamentoPedido.builder()
                .pedidoId(pedido.getId())
                .gateway(gateways.ativo().nome())
                .referenciaExterna(RESERVA + UUID.randomUUID())
                .formaPagamento(FormaPagamentoLoja.CARTAO_CREDITO)
                .valor(opcao.total())
                .valorJuros(opcao.juros())
                .parcelas(parcelas)
                .cartaoBandeira(cartao.getBandeira())
                .cartaoFinal(cartao.getFinalCartao())
                .scoreAntifraude(avaliacao.score())
                .motivosAntifraude(avaliacao.motivos().isEmpty() ? null : avaliacao.motivosTexto())
                .chaveIdempotencia(chave)
                .build();
        if (avaliacao.decisao() == Antifraude.Decisao.RECUSAR) {
            pagamento.setReferenciaExterna("ANTIFRAUDE-" + UUID.randomUUID());
            pagamento.setMotivoRecusa("Pagamento recusado pela análise de risco");
            pagamento.transitar(SituacaoPagamento.RECUSADO);
            pedido.setFormaPagamento(FormaPagamentoLoja.CARTAO_CREDITO);
            pedido.aplicarJuros(opcao.juros());
            cancelarAnteriores(pedido.getId(), null);
            pushService.pagamento(pagamento);
            return pronto(pagamentoRepository.save(pagamento), pedido, tokenCarrinho);
        }

        var solicitacao = new SolicitacaoCobranca(pedido.getId(), FormaPagamentoLoja.CARTAO_CREDITO, opcao.total(),
                parcelas, cartao.getToken(), cartao.getBandeira(), cartao.getFinalCartao(), null, loja.getNome(),
                pedido.getClienteLoja().getEmail());
        pagamento = pagamentoRepository.save(pagamento);
        return new Preparo(null, new Reserva(pagamento.getId(), solicitacao, FormaPagamentoLoja.CARTAO_CREDITO,
                avaliacao.decisao() == Antifraude.Decisao.ANALISAR));
    }

    private ResultadoCobranca cobrar(SolicitacaoCobranca solicitacao) {
        try {
            return gateways.ativo().cobrar(solicitacao);
        } catch (BusinessException e) {
            throw e;
        } catch (RuntimeException e) {
            log.error("Gateway {} falhou ao cobrar o pedido {}", gateways.ativo().nome(), solicitacao.pedidoId(), e);
            throw new BusinessException(LojaVirtualErrorCode.PAGAMENTO_GATEWAY_INDISPONIVEL);
        }
    }

    private Pedido pedidoDoCarrinho(String tokenCarrinho, boolean travar) {
        var carrinho = carrinhoRepository.findByToken(tokenCarrinho)
                .orElseThrow(() -> NotFoundException.of("Carrinho", tokenCarrinho));
        var pedido = travar
                ? pedidoRepository.idDoCarrinho(carrinho.getId()).flatMap(pedidoRepository::buscarParaAtualizar)
                : pedidoRepository.findByCarrinhoId(carrinho.getId());
        return pedido.orElseThrow(() -> NotFoundException.of("Pedido do carrinho", tokenCarrinho));
    }

    private PagamentoResponse montar(PagamentoPedido pagamento, Pedido pedido, String token) {
        return assembler.montar(pagamento, pedido.getSituacao(), token);
    }
}
