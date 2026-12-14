package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.loja.dto.SolicitarDevolucaoRequest;
import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.common.jpa.PaginatedFetchSupport;
import br.com.cactusdigital.erp.loja.dto.MeuPedidoResponse;
import br.com.cactusdigital.erp.loja.entity.AcessoCliente;
import br.com.cactusdigital.erp.loja.dto.AvaliarRequest;
import br.com.cactusdigital.erp.loja.entity.ClienteLoja;
import br.com.cactusdigital.erp.loja.entity.Devolucao;
import br.com.cactusdigital.erp.loja.entity.EventoNotificacao;
import br.com.cactusdigital.erp.loja.entity.Loja;
import br.com.cactusdigital.erp.loja.entity.NotificacaoLoja;
import br.com.cactusdigital.erp.loja.entity.Pedido;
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
    private static final SecureRandom SORTEIO = new SecureRandom();

    private final LojaRepository lojaRepository;
    private final ClienteLojaRepository clienteRepository;
    private final AcessoClienteRepository repository;
    private final NotificacaoLojaRepository notificacaoRepository;
    private final PedidoRepository pedidoRepository;
    private final DevolucaoRepository devolucaoRepository;
    private final DevolucaoService devolucaoService;
    private final AvaliacaoService avaliacaoService;
    private final br.com.cactusdigital.erp.loja.repository.AvaliacaoProdutoRepository avaliacaoRepository;
    private final br.com.cactusdigital.erp.loja.repository.VarianteProdutoLojaRepository varianteRepository;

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

    @Transactional(readOnly = true)
    public Page<MeuPedidoResponse> pedidos(String subdominio, String sessao, Pageable pageable) {
        ClienteLoja cliente = clienteDaLoja(sessaoVigente(sessao), buscarLoja(subdominio));
        Page<Pedido> pagina = pedidoRepository.findByClienteLojaId(cliente.getId(), pageable);
        Map<Long, Devolucao> devolucoes = devolucaoRepository
                .findByPedidoIdIn(pagina.getContent().stream().map(Pedido::getId).toList()).stream()
                .collect(Collectors.toMap(Devolucao::getPedidoId, Function.identity()));
        java.util.Set<Long> avaliados = new java.util.HashSet<>(avaliacaoRepository.produtosAvaliadosPor(cliente.getId()));
        return PaginatedFetchSupport.comColecoesCarregadas(pagina, Pedido::getId, pedidoRepository::buscarComItens,
                p -> paraResposta(p, devolucoes.get(p.getId()), avaliados));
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
        String link = urlVitrine.replace("{subdominio}", loja.getSubdominio()) + "/entrar?token=" + token;
        notificacaoRepository.save(NotificacaoLoja.builder()
                .evento(EventoNotificacao.ACESSO_CONTA)
                .destinatario(cliente.getEmail())
                .assunto("Seu acesso aos pedidos — " + loja.getNome())
                .corpo("Olá, " + cliente.getNome() + "!\n\nPara ver os seus pedidos, abra o link abaixo. "
                        + "Ele vale por " + VALIDADE_LINK.toMinutes() + " minutos e só funciona uma vez.\n\n" + link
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

    private MeuPedidoResponse paraResposta(Pedido p, Devolucao d, java.util.Set<Long> avaliados) {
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
                                    entregue && produto != null && !avaliados.contains(produto));
                        })
                        .toList(),
                d == null && devolucaoService.podeDevolver(p),
                d == null ? null : d.getSituacao(),
                d == null ? null : d.getResposta());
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
