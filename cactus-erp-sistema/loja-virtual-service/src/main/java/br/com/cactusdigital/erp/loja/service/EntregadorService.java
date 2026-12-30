package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.loja.config.EscopoLoja;
import br.com.cactusdigital.erp.loja.dto.EntregadorDtos.*;
import br.com.cactusdigital.erp.loja.entity.Entregador;
import br.com.cactusdigital.erp.loja.entity.EtapaDelivery;
import br.com.cactusdigital.erp.loja.entity.FormaPagamentoLoja;
import br.com.cactusdigital.erp.loja.entity.Loja;
import br.com.cactusdigital.erp.loja.entity.Pedido;
import br.com.cactusdigital.erp.loja.entity.SituacaoPedido;
import br.com.cactusdigital.erp.loja.exception.LojaVirtualErrorCode;
import br.com.cactusdigital.erp.loja.repository.EntregadorRepository;
import br.com.cactusdigital.erp.loja.repository.LojaRepository;
import br.com.cactusdigital.erp.loja.repository.PedidoRepository;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Entregadores da loja. O painel fica atrás do RBAC e do {@link EscopoLoja}; a página do entregador usa só o
 * token do link, que alcança apenas os pedidos atribuídos a ele.
 */
@Service
@RequiredArgsConstructor
public class EntregadorService {

    private static final int MAX_TENTATIVAS = 5;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final List<SituacaoPedido> ABERTOS =
            List.of(SituacaoPedido.PAGO, SituacaoPedido.EM_SEPARACAO, SituacaoPedido.ENVIADO);

    private final EntregadorRepository repository;
    private final PedidoRepository pedidos;
    private final LojaRepository lojas;
    private final PedidoService pedidoService;
    private final EscopoLoja escopo;
    private final IntegracaoFinanceiraService integracaoFinanceira;

    @Transactional(readOnly = true)
    public List<Response> listar(Long lojaId) {
        lojaId = escopo.resolver(lojaId);
        List<Entregador> lista = lojaId != null ? repository.findByLojaIdOrderByNome(lojaId) : repository.findAll();
        return lista.stream().map(this::resposta).toList();
    }

    @Transactional
    public Response criar(Request request) {
        Long lojaId = escopo.resolver(request.lojaId());
        if (lojaId == null || !lojas.existsById(lojaId)) {
            throw NotFoundException.of("Loja", lojaId);
        }
        Entregador e = Entregador.builder().lojaId(lojaId).nome(request.nome().trim()).telefone(request.telefone())
                .ativo(!Boolean.FALSE.equals(request.ativo())).build();
        return resposta(repository.save(e));
    }

    @Transactional
    public Response atualizar(Long id, Request request) {
        Entregador e = buscar(id);
        e.setNome(request.nome().trim());
        e.setTelefone(request.telefone());
        e.setAtivo(!Boolean.FALSE.equals(request.ativo()));
        if (!e.isAtivo()) {
            limparLink(e);
        }
        return resposta(e);
    }

    /** Gera um link novo; o anterior deixa de valer. */
    @Transactional
    public Link gerarLink(Long id, Integer horas) {
        Entregador e = buscar(id);
        if (!e.isAtivo()) {
            throw new ConflictException(LojaVirtualErrorCode.ENTREGADOR_INDISPONIVEL);
        }
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        e.setTokenHash(hash(token));
        e.setTokenExpiraEm(Instant.now().plus(Duration.ofHours(horas == null ? 24 : horas)));
        return new Link(token, e.getTokenExpiraEm());
    }

    @Transactional
    public void revogarLink(Long id) {
        limparLink(buscar(id));
    }

    @Transactional(readOnly = true)
    public Atribuicao atribuicao(Long pedidoId) {
        return atribuicaoDe(pedidoService.buscarEntidade(pedidoId));
    }

    @Transactional
    public Atribuicao atribuir(Long pedidoId, Long entregadorId) {
        Pedido pedido = pedidoService.buscarEntidadeParaAtualizar(pedidoId);
        if (pedido.getSituacao() == SituacaoPedido.ENTREGUE || pedido.getSituacao() == SituacaoPedido.CANCELADO
                || pedido.getSituacao() == SituacaoPedido.DEVOLVIDO
                || FreteService.RETIRADA_NA_LOJA.equals(pedido.getServicoFrete())) {
            throw new ConflictException(LojaVirtualErrorCode.PEDIDO_SITUACAO_INVALIDA);
        }
        if (entregadorId != null) {
            Entregador e = buscar(entregadorId);
            if (!e.isAtivo() || !e.getLojaId().equals(pedido.getLojaId())) {
                throw new ConflictException(LojaVirtualErrorCode.ENTREGADOR_INDISPONIVEL);
            }
            if (pedido.getCodigoEntrega() == null) {
                pedido.setCodigoEntrega(String.format("%04d", RANDOM.nextInt(10_000)));
            }
        }
        pedido.setEntregadorId(entregadorId);
        pedido.setTentativasCodigo(0);
        return atribuicaoDe(pedido);
    }

    @Transactional(readOnly = true)
    public Painel painel(String token) {
        Entregador e = autenticar(token);
        List<Entrega> entregas = pedidos.findByEntregadorIdAndSituacaoInOrderById(e.getId(), ABERTOS).stream()
                .map(this::entrega).toList();
        return new Painel(e.getNome(), lojas.findById(e.getLojaId()).map(Loja::getNome).orElse(""), entregas);
    }

    @Transactional
    public void saiu(String token, Long pedidoId) {
        Pedido pedido = doEntregador(autenticar(token), pedidoId);
        if (pedido.getSituacao() != SituacaoPedido.ENVIADO) {
            pedidoService.marcarEtapa(pedidoId, EtapaDelivery.SAIU_PARA_ENTREGA);
        }
    }

    /** O erro de código não desfaz a transação: a contagem de tentativas precisa ficar gravada. */
    @Transactional(noRollbackFor = ConflictException.class)
    public void entregar(String token, Long pedidoId, String codigo) {
        Pedido pedido = doEntregador(autenticar(token), pedidoId);
        if (pedido.getSituacao() != SituacaoPedido.ENVIADO) {
            throw new ConflictException(LojaVirtualErrorCode.PEDIDO_SITUACAO_INVALIDA);
        }
        if (pedido.getTentativasCodigo() >= MAX_TENTATIVAS) {
            throw new ConflictException(LojaVirtualErrorCode.CODIGO_ENTREGA_BLOQUEADO);
        }
        if (!Objects.equals(pedido.getCodigoEntrega(), codigo.trim())) {
            pedido.setTentativasCodigo(pedido.getTentativasCodigo() + 1);
            throw new ConflictException(LojaVirtualErrorCode.CODIGO_ENTREGA_INVALIDO);
        }
        pedidoService.marcarEntregue(pedidoId);
    }

    @Transactional(readOnly = true)
    public Acerto acerto(Long entregadorId) {
        buscar(entregadorId);
        return totalizar(pedidos.findByEntregadorIdAndSituacaoAndAcertoEmIsNullOrderById(entregadorId, SituacaoPedido.ENTREGUE));
    }

    /** Fecha só os pedidos que o usuário conferiu; um já acertado ou de outro entregador recusa o lote. */
    @Transactional
    public Acerto fecharAcerto(Long entregadorId, List<Long> pedidoIds, Long contaBancariaId, Long contaTaxaId) {
        buscar(entregadorId);
        List<Pedido> lote = new ArrayList<>();
        for (Long id : pedidoIds.stream().distinct().sorted().toList()) {
            Pedido p = pedidoService.buscarEntidadeParaAtualizar(id);
            if (!entregadorId.equals(p.getEntregadorId()) || p.getSituacao() != SituacaoPedido.ENTREGUE || p.getAcertoEm() != null) {
                throw new ConflictException(LojaVirtualErrorCode.PEDIDO_SITUACAO_INVALIDA);
            }
            p.setAcertoEm(Instant.now());
            if (contaBancariaId != null && p.getFormaPagamento() == FormaPagamentoLoja.DINHEIRO) {
                integracaoFinanceira.registrarRecebimento(p, contaBancariaId);
            }
            if (contaTaxaId != null) {
                integracaoFinanceira.registrarTaxaEntregador(p, contaTaxaId);
            }
            lote.add(p);
        }
        return totalizar(lote);
    }

    private Acerto totalizar(List<Pedido> lista) {
        List<LinhaAcerto> linhas = lista.stream()
                .map(p -> new LinhaAcerto(p.getId(), p.getDataEntrega(), p.getFormaPagamento(),
                        p.getValorFrete() == null ? BigDecimal.ZERO : p.getValorFrete(),
                        p.getFormaPagamento() == FormaPagamentoLoja.DINHEIRO ? p.getValorTotal() : BigDecimal.ZERO))
                .toList();
        BigDecimal taxas = linhas.stream().map(LinhaAcerto::taxa).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal dinheiro = linhas.stream().map(LinhaAcerto::dinheiro).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new Acerto(linhas, taxas, dinheiro, dinheiro.subtract(taxas));
    }

    private Entrega entrega(Pedido p) {
        String endereco = String.join(", ", Stream.of(p.getLogradouroEntrega(), p.getNumeroEntrega(), p.getComplementoEntrega(),
                p.getBairroEntrega(), p.getMunicipioEntrega()).filter(s -> s != null && !s.isBlank()).toList());
        List<Item> itens = p.getItens().stream()
                .map(i -> new Item(i.getNomeSnapshot(), i.getQuantidade(),
                        i.getOpcoes() == null ? List.of() : i.getOpcoes().stream().map(o -> o.nome()).toList(), i.getObservacao()))
                .toList();
        return new Entrega(p.getId(), p.getSituacao(), p.getEtapa(), p.getClienteLoja().getNome(), p.getClienteLoja().getTelefone(),
                endereco, p.getFormaPagamento(), p.getValorTotal(), p.getTrocoPara(), itens);
    }

    private Entregador autenticar(String token) {
        return repository.findByTokenHash(hash(token))
                .filter(e -> e.isAtivo() && e.getTokenExpiraEm() != null && e.getTokenExpiraEm().isAfter(Instant.now()))
                .orElseThrow(() -> NotFoundException.of("Link de entregador", "inválido ou expirado"));
    }

    private Pedido doEntregador(Entregador e, Long pedidoId) {
        return pedidos.buscarParaAtualizar(pedidoId)
                .filter(p -> e.getId().equals(p.getEntregadorId()) && e.getLojaId().equals(p.getLojaId()))
                .orElseThrow(() -> NotFoundException.of("Pedido", pedidoId));
    }

    private Entregador buscar(Long id) {
        Entregador e = repository.findById(id).orElseThrow(() -> NotFoundException.of("Entregador", id));
        escopo.exigir(e.getLojaId());
        return e;
    }

    private Atribuicao atribuicaoDe(Pedido p) {
        return new Atribuicao(p.getEntregadorId(), p.getEntregadorId() == null ? null
                : repository.findById(p.getEntregadorId()).map(Entregador::getNome).orElse(null));
    }

    private Response resposta(Entregador e) {
        return new Response(e.getId(), e.getLojaId(), e.getNome(), e.getTelefone(), e.isAtivo(),
                e.getTokenHash() == null ? null : e.getTokenExpiraEm());
    }

    private static void limparLink(Entregador e) {
        e.setTokenHash(null);
        e.setTokenExpiraEm(null);
    }

    private static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
