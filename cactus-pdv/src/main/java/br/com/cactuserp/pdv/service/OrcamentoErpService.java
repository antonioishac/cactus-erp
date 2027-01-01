package br.com.cactuserp.pdv.service;

import br.com.cactuserp.pdv.entity.PdvVendaCabecalho;
import br.com.cactuserp.pdv.entity.PdvVendaDetalhe;
import br.com.cactuserp.pdv.entity.Produto;
import br.com.cactuserp.pdv.entity.SimNao;
import br.com.cactuserp.pdv.entity.StatusVenda;
import br.com.cactuserp.pdv.repository.ClienteRepository;
import br.com.cactuserp.pdv.repository.PdvVendaCabecalhoRepository;
import br.com.cactuserp.pdv.repository.ProdutoRepository;
import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import com.fasterxml.jackson.databind.JsonNode;

/**
 * Orçamento aprovado no ERP vendido no caixa, e o vendedor da venda. Sempre online (via sincronizacao-service).
 * <p>
 * Antes de lançar os itens o cupom <b>reserva</b> o orçamento no ERP, com uma referência única; é isso que impede a
 * segunda venda. Cupom cancelado devolve a reserva na próxima consulta ou em até 5 minutos.
 */
@Service
public class OrcamentoErpService {

    private static final Logger LOGGER = LoggerFactory.getLogger(OrcamentoErpService.class);
    /** Marca em TEXTO_OPCOES a linha vinda de orçamento. */
    static final String TEXTO_ITEM = "Orçamento ";
    private static final String CAMINHO = "/api/v1/sync/orcamentos";

    public record Item(long produtoErp, BigDecimal quantidade, BigDecimal valorUnitario, BigDecimal valorDesconto) {}

    public record Orcamento(long id, String codigo, String vendedorNome, Long vendedorId, Long clienteErp,
            BigDecimal valorFrete, BigDecimal valorTotal, List<Item> itens) {}

    public record Vendedor(long id, String nome) {
        @Override
        public String toString() {
            return id == 0 ? nome : id + " - " + nome;
        }
    }

    private final ErpSincronizacaoClient erp;
    private final VendaService vendaService;
    private final PdvVendaCabecalhoRepository cabecalhoRepository;
    private final ProdutoRepository produtoRepository;
    private final ClienteRepository clienteRepository;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transacao;
    private final Long filialId;

    private volatile List<Vendedor> vendedores = List.of();

    public OrcamentoErpService(ErpSincronizacaoClient erp, VendaService vendaService,
            PdvVendaCabecalhoRepository cabecalhoRepository, ProdutoRepository produtoRepository,
            ClienteRepository clienteRepository, JdbcTemplate jdbc, TransactionTemplate transacao, @Value("${cactus.pdv.sync.loja-id:}") String filialId) {
        this.erp = erp;
        this.vendaService = vendaService;
        this.cabecalhoRepository = cabecalhoRepository;
        this.produtoRepository = produtoRepository;
        this.clienteRepository = clienteRepository;
        this.jdbc = jdbc;
        this.transacao = transacao;
        this.filialId = filialId == null || filialId.isBlank() ? null : Long.valueOf(filialId.trim());
    }

    public boolean configurado() {
        return erp.configurado() && filialId != null;
    }

    /** Orçamentos aprovados desta filial; antes devolve as reservas de cupons cancelados. */
    public List<Orcamento> aprovados() {
        devolverReservasCanceladas();
        List<Orcamento> lista = new ArrayList<>();
        for (JsonNode o : erp.get(CAMINHO, Map.of("lojaId", filialId))) {
            lista.add(ler(o));
        }
        return lista;
    }

    /** Última lista lida fica em memória: sem conexão o caixa ainda identifica o vendedor. */
    public List<Vendedor> vendedores() {
        try {
            List<Vendedor> lista = new ArrayList<>();
            for (JsonNode v : erp.get("/api/v1/sync/vendedores", Map.of("lojaId", filialId))) {
                lista.add(new Vendedor(v.path("id").asLong(), v.path("nome").asText()));
            }
            vendedores = List.copyOf(lista);
        } catch (IllegalStateException ex) {
            if (vendedores.isEmpty()) {
                throw ex;
            }
            LOGGER.warn("Vendedores do ERP indisponíveis, usando a última lista: {}", ex.getMessage());
        }
        return vendedores;
    }

    /** {@code vendedor} nulo tira o vendedor do cupom. Fora do hash, como o cliente. */
    public PdvVendaCabecalho definirVendedor(PdvVendaCabecalho cupom, Vendedor vendedor) {
        return transacao.execute(status -> {
            PdvVendaCabecalho atual = aberto(cupom.getId());
            atual.setIdVendedorErp(vendedor == null ? null : vendedor.id());
            atual.setNomeVendedor(vendedor == null ? null : limitar(vendedor.nome()));
            return cabecalhoRepository.save(atual);
        });
    }

    /** Vendedor de um item só; {@code vendedor} nulo volta a valer o da venda. Fora do hash, como o do cupom. */
    public void definirVendedorDoItem(PdvVendaCabecalho cupom, int numeroItem, Vendedor vendedor) {
        transacao.executeWithoutResult(status -> {
            var item = vendaService.listarDetalhes(aberto(cupom.getId())).stream()
                    .filter(d -> d.getItem() != null && d.getItem() == numeroItem && d.getCancelado() != SimNao.S)
                    .findFirst().orElseThrow(() -> new IllegalStateException("Item " + numeroItem + " não está no cupom."));
            item.setIdVendedorErp(vendedor == null ? null : vendedor.id());
            item.setNomeVendedor(vendedor == null ? null : limitar(vendedor.nome()));
        });
    }

    /** Reserva no ERP e lança os itens no cupom vazio, com os preços e descontos do orçamento. */
    public PdvVendaCabecalho importar(Orcamento escolhido, PdvVendaCabecalho cupom) {
        PdvVendaCabecalho atual = aberto(cupom.getId());
        if (atual.getIdOrcamentoErp() != null
                || vendaService.listarDetalhes(atual).stream().anyMatch(d -> d.getCancelado() != SimNao.S)) {
            throw new IllegalStateException("Finalize ou cancele a venda atual antes de importar um orçamento.");
        }
        if (escolhido.valorFrete() != null && escolhido.valorFrete().signum() > 0) {
            throw new IllegalStateException("Orçamento com frete deve ser convertido em venda no ERP.");
        }
        String referencia = referencia(atual);
        // grava a intenção antes da chamada: se a resposta se perder, o cancelamento do cupom devolve a reserva
        transacao.executeWithoutResult(status -> aberto(atual.getId()).setIdOrcamentoErp(escolhido.id()));
        try {
            Orcamento reservado = ler(erp.post(caminho(escolhido.id(), "reservar", referencia), Map.of()));
            return transacao.execute(status -> lancar(reservado, aberto(atual.getId())));
        } catch (IllegalStateException ex) {
            devolver(escolhido.id(), atual.getId(), referencia);
            throw ex;
        }
    }

    /** Não espera alguém abrir o Ctrl+O: cupom cancelado devolve o orçamento ao ERP. */
    @Scheduled(fixedDelayString = "${cactus.pdv.orcamento.devolucao-intervalo-ms:300000}", initialDelay = 150_000)
    public void devolverReservasAgendado() {
        if (!configurado()) {
            return;
        }
        try {
            devolverReservasCanceladas();
        } catch (RuntimeException ex) {
            LOGGER.debug("Reservas de orçamento não devolvidas agora: {}", ex.getMessage());
        }
    }

    void devolverReservasCanceladas() {
        for (PdvVendaCabecalho c : cabecalhoRepository.findByStatusVendaAndIdOrcamentoErpIsNotNull(StatusVenda.C)) {
            devolver(c.getIdOrcamentoErp(), c.getId(), referencia(c));
        }
    }

    /** Melhor esforço: falhando, o cupom guarda o orçamento e a devolução é refeita depois de cancelado. */
    private void devolver(long orcamentoId, long cupomId, String referencia) {
        try {
            erp.post(caminho(orcamentoId, "liberar", referencia), Map.of());
            transacao.executeWithoutResult(status -> cabecalhoRepository.findById(cupomId)
                    .ifPresent(c -> c.setIdOrcamentoErp(null)));
        } catch (IllegalStateException ex) {
            LOGGER.warn("Reserva do orçamento {} não devolvida: {}", orcamentoId, ex.getMessage());
        }
    }

    private PdvVendaCabecalho lancar(Orcamento orcamento, PdvVendaCabecalho cupom) {
        Map<Item, Produto> produtos = new LinkedHashMap<>();
        for (Item item : orcamento.itens()) {
            Long id = jdbc.query("SELECT ID FROM PRODUTO WHERE ID_ERP = ?",
                    rs -> rs.next() ? rs.getLong(1) : null, item.produtoErp());
            if (id == null) {
                throw new IllegalStateException("Produto #" + item.produtoErp()
                        + " do orçamento não está no PDV. Sincronize e importe de novo.");
            }
            produtos.put(item, produtoRepository.findById(id).orElseThrow());
        }
        produtos.forEach((item, produto) -> vendaService.adicionarItemDeOrcamento(cupom, produto, item.quantidade(),
                item.valorUnitario(), item.valorDesconto(), TEXTO_ITEM + orcamento.id()));
        if (orcamento.clienteErp() != null) {
            Long clienteId = jdbc.query("SELECT ID FROM CLIENTE WHERE ID_ERP = ?",
                    rs -> rs.next() ? rs.getLong(1) : null, orcamento.clienteErp());
            if (clienteId != null) {
                clienteRepository.findById(clienteId).ifPresent(c -> vendaService.atualizarCliente(cupom, c));
            }
        }
        cupom.setIdVendedorErp(orcamento.vendedorId());
        cupom.setNomeVendedor(limitar(orcamento.vendedorNome()));
        return cabecalhoRepository.save(cupom);
    }

    private PdvVendaCabecalho aberto(long cupomId) {
        PdvVendaCabecalho cupom = cabecalhoRepository.findById(cupomId).orElseThrow();
        if (!cupom.estaAberto()) {
            throw new IllegalStateException("Só é possível alterar um cupom aberto.");
        }
        return cupom;
    }

    /** Data de abertura na referência: banco do PDV recriado repete o id do cupom. */
    private static String referencia(PdvVendaCabecalho c) {
        return c.getIdDispositivo() + "-" + c.getId() + "-" + c.getDataVenda() + "-" + c.getHoraVenda();
    }

    private String caminho(long id, String acao, String referencia) {
        return CAMINHO + "/" + id + "/" + acao + "?lojaId=" + filialId + "&referencia="
                + URLEncoder.encode(referencia, StandardCharsets.UTF_8);
    }

    static Orcamento ler(JsonNode o) {
        List<Item> itens = new ArrayList<>();
        for (JsonNode i : o.path("itens")) {
            itens.add(new Item(i.path("produtoId").asLong(), i.path("quantidade").decimalValue(),
                    i.path("valorUnitario").decimalValue(),
                    i.hasNonNull("valorDesconto") ? i.get("valorDesconto").decimalValue() : BigDecimal.ZERO));
        }
        return new Orcamento(o.path("id").asLong(), o.hasNonNull("codigo") ? o.get("codigo").asText() : "",
                o.path("vendedorNome").asText(), o.hasNonNull("vendedorId") ? o.get("vendedorId").asLong() : null,
                o.hasNonNull("clienteId") ? o.get("clienteId").asLong() : null,
                o.hasNonNull("valorFrete") ? o.get("valorFrete").decimalValue() : null,
                o.path("valorTotal").decimalValue(), List.copyOf(itens));
    }

    private static String limitar(String nome) {
        return nome == null || nome.length() <= 100 ? nome : nome.substring(0, 100);
    }
}
