package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.loja.dto.SolicitarDevolucaoRequest;
import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.common.jpa.PaginatedFetchSupport;
import br.com.cactusdigital.erp.loja.dto.MeusDadosResponse;
import br.com.cactusdigital.erp.loja.dto.MeuPedidoResponse;
import br.com.cactusdigital.erp.loja.entity.AcessoCliente;
import br.com.cactusdigital.erp.loja.dto.AvaliarRequest;
import br.com.cactusdigital.erp.loja.entity.ClienteLoja;
import br.com.cactusdigital.erp.loja.entity.Devolucao;
import br.com.cactusdigital.erp.loja.entity.EventoNotificacao;
import br.com.cactusdigital.erp.loja.entity.Loja;
import br.com.cactusdigital.erp.loja.entity.NotificacaoLoja;
import br.com.cactusdigital.erp.loja.entity.Pedido;
import br.com.cactusdigital.erp.loja.entity.SituacaoPedido;
import br.com.cactusdigital.erp.loja.entity.SituacaoAssinatura;
import br.com.cactusdigital.erp.loja.entity.TipoAcesso;
import br.com.cactusdigital.erp.loja.exception.LojaVirtualErrorCode;
import br.com.cactusdigital.erp.loja.repository.AcessoClienteRepository;
import br.com.cactusdigital.erp.loja.repository.ClienteLojaRepository;
import br.com.cactusdigital.erp.loja.repository.DevolucaoRepository;
import br.com.cactusdigital.erp.loja.repository.LojaRepository;
import br.com.cactusdigital.erp.loja.repository.NotificacaoLojaRepository;
import br.com.cactusdigital.erp.loja.repository.PedidoRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Conta do comprador sem senha. O pedido de link responde igual para e-mail com ou sem pedidos (não revela quem é
 * cliente), e o endereço do link vem de configuração — nunca do que a requisição informou.
 */
@Service
@RequiredArgsConstructor
public class ContaClienteService {

    static final Duration VALIDADE_LINK = Duration.ofMinutes(30);
    static final Duration VALIDADE_SESSAO = Duration.ofDays(30);
    static final int LINKS_ATIVOS_MAXIMOS = 3;
    static final Duration VALIDADE_CODIGO = Duration.ofMinutes(10);
    static final int TENTATIVAS_CODIGO = 5;
    private static final SecureRandom SORTEIO = new SecureRandom();
    private static final java.util.Set<SituacaoPedido> EM_ANDAMENTO = java.util.EnumSet.of(
            SituacaoPedido.AGUARDANDO_PAGAMENTO, SituacaoPedido.PAGO, SituacaoPedido.EM_SEPARACAO, SituacaoPedido.ENVIADO);

    private final LojaRepository lojaRepository;
    private final ClienteLojaRepository clienteRepository;
    private final AcessoClienteRepository repository;
    private final NotificacaoLojaRepository notificacaoRepository;
    private final PedidoRepository pedidoRepository;
    private final DevolucaoRepository devolucaoRepository;
    private final br.com.cactusdigital.erp.loja.repository.CarrinhoRepository carrinhoRepository;
    private final DevolucaoService devolucaoService;
    private final TrocaService trocaService;
    private final AvaliacaoService avaliacaoService;
    private final br.com.cactusdigital.erp.loja.repository.AvaliacaoProdutoRepository avaliacaoRepository;
    private final br.com.cactusdigital.erp.loja.repository.VarianteProdutoLojaRepository varianteRepository;
    private final br.com.cactusdigital.erp.loja.repository.EntregadorRepository entregadorRepository;

    @org.springframework.beans.factory.annotation.Autowired
    @org.springframework.context.annotation.Lazy
    private PushService pushService;

    @org.springframework.beans.factory.annotation.Autowired
    @org.springframework.context.annotation.Lazy
    private FidelidadeService fidelidade;

    @Value("${cactus.loja.vitrine.url}")
    private String urlVitrine;

    @Transactional
    public void pedirAcesso(String subdominio, String email) {
        Loja loja = buscarLoja(subdominio);
        clienteRepository.findByLojaIdAndEmail(loja.getId(), email.trim())
                .filter(c -> repository.countByClienteLojaIdAndTipoAndEncerradoEmIsNullAndExpiraEmAfter(
                        c.getId(), TipoAcesso.LINK, Instant.now()) < LINKS_ATIVOS_MAXIMOS)
                .ifPresent(c -> enviarLink(loja, c));
    }

    @Transactional
    public String confirmar(String subdominio, String token) {
        Loja loja = buscarLoja(subdominio);
        AcessoCliente link = repository.buscarParaConsumir(hash(token), TipoAcesso.LINK)
                .filter(this::vigente)
                .orElseThrow(ContaClienteService::invalido);
        clienteDaLoja(link, loja);
        link.setEncerradoEm(Instant.now());
        return criar(link.getClienteLojaId(), TipoAcesso.SESSAO, VALIDADE_SESSAO);
    }

    /**
     * Mesmo erro para e-mail desconhecido, código errado, vencido ou esgotado. A tentativa errada é gravada apesar da
     * exceção; com 3 pedidos ativos e 5 tentativas cada, são no máximo 15 palpites por conta a cada 30 minutos.
     */
    @Transactional(noRollbackFor = BusinessException.class)
    public String confirmarCodigo(String subdominio, String email, String codigo) {
        Loja loja = buscarLoja(subdominio);
        AcessoCliente link = clienteRepository.findByLojaIdAndEmail(loja.getId(), email.trim())
                .flatMap(c -> repository.findFirstByClienteLojaIdAndTipoAndEncerradoEmIsNullOrderByIdDesc(c.getId(), TipoAcesso.LINK))
                .filter(this::vigente)
                .filter(a -> a.getCodigoHash() != null && a.getTentativas() < TENTATIVAS_CODIGO
                        && a.getExpiraEm().minus(VALIDADE_LINK).plus(VALIDADE_CODIGO).isAfter(Instant.now()))
                .orElseThrow(ContaClienteService::invalido);
        if (!link.getCodigoHash().equals(hash(link.getTokenHash() + codigo))) {
            link.setTentativas(link.getTentativas() + 1);
            throw invalido();
        }
        link.setEncerradoEm(Instant.now());
        return criar(link.getClienteLojaId(), TipoAcesso.SESSAO, VALIDADE_SESSAO);
    }

    @Transactional(readOnly = true)
    public Page<MeuPedidoResponse> pedidos(String subdominio, String sessao, Pageable pageable) {
        ClienteLoja cliente = clienteDaLoja(sessaoVigente(sessao), buscarLoja(subdominio));
        Page<Pedido> pagina = pedidoRepository.findByClienteLojaId(cliente.getId(), pageable);
        Map<Long, Devolucao> devolucoes = devolucaoRepository
                .findByPedidoIdIn(pagina.getContent().stream().map(Pedido::getId).toList()).stream()
                .collect(Collectors.toMap(Devolucao::getPedidoId, Function.identity()));
        java.util.Set<Long> avaliados = new java.util.HashSet<>(avaliacaoRepository.produtosAvaliadosPor(cliente.getId()));
        Map<Long, String> entregadores = entregadorRepository
                .findAllById(pagina.getContent().stream().map(Pedido::getEntregadorId).filter(java.util.Objects::nonNull).toList())
                .stream().collect(Collectors.toMap(e -> e.getId(), e -> e.getNome()));
        return PaginatedFetchSupport.comColecoesCarregadas(pagina, Pedido::getId, pedidoRepository::buscarComItens,
                p -> paraResposta(p, devolucoes.get(p.getId()), avaliados,
                        p.getEntregadorId() == null || p.getSituacao() == SituacaoPedido.CANCELADO
                                ? null : entregadores.get(p.getEntregadorId())));
    }

    @Transactional
    public void avaliar(String subdominio, String sessao, Long pedidoId, AvaliarRequest request) {
        ClienteLoja cliente = clienteDaLoja(sessaoVigente(sessao), buscarLoja(subdominio));
        pedidoRepository.findByIdAndClienteLojaId(pedidoId, cliente.getId())
                .orElseThrow(() -> NotFoundException.of("Pedido", pedidoId));
        avaliacaoService.avaliar(pedidoRepository.findById(pedidoId).orElseThrow(), request.produtoId(), request.nota(),
                request.comentario());
    }

    @Transactional
    public void pedirDevolucao(String subdominio, String sessao, Long pedidoId, SolicitarDevolucaoRequest request) {
        ClienteLoja cliente = clienteDaLoja(sessaoVigente(sessao), buscarLoja(subdominio));
        // pedido de outra pessoa responde igual a inexistente
        pedidoRepository.findByIdAndClienteLojaId(pedidoId, cliente.getId())
                .orElseThrow(() -> NotFoundException.of("Pedido", pedidoId));
        devolucaoService.solicitar(pedidoId, request.motivo(), request.itens());
    }

    /** Direito de acesso (LGPD): tudo o que a loja tem do comprador, em formato legível por máquina. */
    @Transactional(readOnly = true)
    public MeusDadosResponse meusDados(String subdominio, String sessao) {
        ClienteLoja cliente = clienteDaLoja(sessaoVigente(sessao), buscarLoja(subdominio));
        var pedidos = pedidoRepository.findByClienteLojaId(cliente.getId()).stream()
                .map(p -> new MeusDadosResponse.Pedido(p.getId(), p.getDataCriacao(), p.getSituacao().name(), p.getValorTotal(),
                        endereco(p), p.getItens().stream()
                                .map(i -> new MeusDadosResponse.Item(i.getNomeSnapshot() + br.com.cactusdigital.erp.loja.entity.OpcaoEscolhida.descrever(i.getOpcoes()), i.getQuantidade(), i.getValorTotal()))
                                .toList()))
                .toList();
        var avaliacoes = avaliacaoRepository.findByClienteLojaId(cliente.getId()).stream()
                .map(a -> new MeusDadosResponse.Avaliacao(a.getPedidoId(), a.getNota(), a.getComentario(), a.getDataCriacao()))
                .toList();
        return new MeusDadosResponse(
                new MeusDadosResponse.Cadastro(cliente.getNome(), cliente.getEmail(), cliente.getTelefone(), cliente.getCpf(),
                        cliente.getDataCriacao()),
                pedidos, avaliacoes,
                "Pedidos concluídos ficam guardados sem identificação do comprador pelo prazo de obrigação fiscal.");
    }

    /**
     * Direito de exclusão (LGPD): apaga a identidade do comprador, as avaliações, as mensagens e os acessos. Os pedidos
     * ficam, sem nome, e-mail, telefone nem CPF, porque a obrigação fiscal exige guardá-los. Com pedido ou devolução em
     * andamento a conta não sai, para não perder o contato de uma entrega.
     */
    @Transactional
    public void excluirConta(String subdominio, String sessao) {
        ClienteLoja cliente = clienteDaLoja(sessaoVigente(sessao), buscarLoja(subdominio));
        if (pedidoRepository.existsByClienteLojaIdAndSituacaoIn(cliente.getId(), EM_ANDAMENTO)
                || devolucaoRepository.existeEmAbertoDoComprador(cliente.getId())) {
            throw new BusinessException(LojaVirtualErrorCode.CONTA_COM_PEDIDO_EM_ANDAMENTO);
        }
        String email = cliente.getEmail();
        pushService.esquecerCliente(cliente.getId());
        fidelidade.esquecer(cliente.getLojaId(), cliente.getId());
        notificacaoRepository.anonimizarDoComprador(cliente.getId(), email);
        carrinhoRepository.esquecerEmail(cliente.getLojaId(), email);
        avaliacaoRepository.deleteByClienteLojaId(cliente.getId());
        repository.apagarDoCliente(cliente.getId());
        cliente.setNome("Cliente removido");
        cliente.setEmail("removido-" + cliente.getId() + "@anonimo.invalid");
        cliente.setTelefone(null);
        cliente.setCpf(null);
    }

    private static String endereco(Pedido p) {
        return java.util.stream.Stream.of(p.getLogradouroEntrega(), p.getNumeroEntrega(), p.getComplementoEntrega(),
                        p.getBairroEntrega(), p.getMunicipioEntrega(), p.getUfEntrega(), p.getCepEntrega())
                .filter(t -> t != null && !t.isBlank()).collect(Collectors.joining(", "));
    }

    @Transactional
    public void sair(String subdominio, String sessao) {
        AcessoCliente acesso = sessaoVigente(sessao);
        clienteDaLoja(acesso, buscarLoja(subdominio));
        acesso.setEncerradoEm(Instant.now());
    }

    @Scheduled(cron = "0 15 3 * * *")
    @Transactional
    public void limparExpirados() {
        repository.apagarExpirados(Instant.now());
    }

    private void enviarLink(Loja loja, ClienteLoja cliente) {
        String token = criar(cliente.getId(), TipoAcesso.LINK, VALIDADE_LINK);
        String codigo = "%06d".formatted(SORTEIO.nextInt(1_000_000));
        repository.findByTokenHashAndTipo(hash(token), TipoAcesso.LINK)
                .ifPresent(a -> a.setCodigoHash(hash(a.getTokenHash() + codigo)));
        String link = urlVitrine.replace("{subdominio}", loja.getSubdominio()) + "/entrar?token=" + token;
        notificacaoRepository.save(NotificacaoLoja.builder()
                .evento(EventoNotificacao.ACESSO_CONTA)
                .destinatario(cliente.getEmail())
                .assunto("Seu acesso aos pedidos — " + loja.getNome())
                .corpo("Olá, " + cliente.getNome() + "!\n\nPara ver os seus pedidos, abra o link abaixo. "
                        + "Ele vale por " + VALIDADE_LINK.toMinutes() + " minutos e só funciona uma vez.\n\n" + link
                        + "\n\nNo aplicativo, digite o código " + codigo + " (vale por " + VALIDADE_CODIGO.toMinutes() + " minutos)."
                        + "\n\nSe você não pediu este acesso, ignore esta mensagem.\n\n" + loja.getNome())
                .build());
    }

    private String criar(Long clienteId, TipoAcesso tipo, Duration validade) {
        byte[] aleatorio = new byte[32];
        SORTEIO.nextBytes(aleatorio);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(aleatorio);
        repository.save(AcessoCliente.builder()
                .clienteLojaId(clienteId)
                .tipo(tipo)
                .tokenHash(hash(token))
                .expiraEm(Instant.now().plus(validade))
                .build());
        return token;
    }

    /** Comprador da sessão nesta loja; sessão ausente, inválida ou de outra loja vale como anônimo. */
    @Transactional(readOnly = true)
    public java.util.Optional<Long> clienteDaSessao(Long lojaId, String sessao) {
        if (sessao == null || sessao.isBlank()) {
            return java.util.Optional.empty();
        }
        return repository.findByTokenHashAndTipo(hash(sessao), TipoAcesso.SESSAO)
                .filter(this::vigente)
                .flatMap(a -> clienteRepository.findById(a.getClienteLojaId()))
                .filter(c -> c.getLojaId().equals(lojaId))
                .map(ClienteLoja::getId);
    }

    private AcessoCliente sessaoVigente(String sessao) {
        if (sessao == null || sessao.isBlank()) {
            throw invalido();
        }
        return repository.findByTokenHashAndTipo(hash(sessao), TipoAcesso.SESSAO)
                .filter(this::vigente)
                .orElseThrow(ContaClienteService::invalido);
    }

    private boolean vigente(AcessoCliente acesso) {
        return acesso.getEncerradoEm() == null && acesso.getExpiraEm().isAfter(Instant.now());
    }

    /** A sessão de uma loja não vale em outra. */
    private ClienteLoja clienteDaLoja(AcessoCliente acesso, Loja loja) {
        return clienteRepository.findById(acesso.getClienteLojaId())
                .filter(c -> c.getLojaId().equals(loja.getId()))
                .orElseThrow(ContaClienteService::invalido);
    }

    private Loja buscarLoja(String subdominio) {
        return lojaRepository
                .findBySubdominioAndSituacaoAndSituacaoAssinatura(
                        subdominio.toLowerCase(Locale.ROOT), Situacao.ATIVO, SituacaoAssinatura.ATIVA)
                .orElseThrow(() -> NotFoundException.of("Loja", subdominio));
    }

    private MeuPedidoResponse paraResposta(Pedido p, Devolucao d, java.util.Set<Long> avaliados,
            String entregador) {
        Map<Long, Long> produtoDaVariante = varianteRepository
                .produtosDasVariantes(p.getItens().stream().map(i -> i.getVarianteProdutoLojaId()).toList()).stream()
                .collect(Collectors.toMap(par -> (Long) par[0], par -> (Long) par[1]));
        boolean entregue = p.getSituacao() == br.com.cactusdigital.erp.loja.entity.SituacaoPedido.ENTREGUE;
        return new MeuPedidoResponse(p.getId(), p.getDataCriacao(), p.getSituacao(), p.getValorTotal(),
                p.getTransportadora(), p.getCodigoRastreio(),
                p.getItens().stream()
                        .map(i -> {
                            Long produto = produtoDaVariante.get(i.getVarianteProdutoLojaId());
                            return new MeuPedidoResponse.Item(i.getId(), i.getNomeSnapshot(), i.getQuantidade(), i.getValorTotal(), produto,
                                    entregue && produto != null && !avaliados.contains(produto), i.getOpcoes(), i.getObservacao(),
                                    i.getVarianteProdutoLojaId(),
                                    d == null && devolucaoService.podeDevolver(p) ? trocaService.opcoesDe(i) : java.util.List.of());
                        })
                        .toList(),
                d == null && devolucaoService.podeDevolver(p),
                d == null ? null : d.getSituacao(),
                d == null ? null : d.getResposta(),
                d == null ? null : d.getCodigoVale(),
                d == null ? null : d.getCodigoRastreioTroca(), p.getEtapa(), p.getTempoEstimadoMin(), p.getFormaPagamento(), entregador);
    }

    private static BusinessException invalido() {
        return new BusinessException(LojaVirtualErrorCode.ACESSO_INVALIDO);
    }

    private static String hash(String token) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
