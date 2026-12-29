package br.com.cactuserp.pdv.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Adicionais/opcionais e meio a meio, cadastrados na loja/delivery (mesmos grupos, mínimo/máximo e regra SOMA/MAIOR).
 * O PDV guarda uma cópia em {@code OPCAO_CATALOGO} para funcionar sem o ERP.
 */
@Service
public class OpcaoProdutoService {

    public record Opcao(String nome, BigDecimal preco) {}

    public record Grupo(String nome, int min, int max, String regraPreco, List<Opcao> opcoes) {
        public boolean cobraSoOMaior() {
            return "MAIOR".equals(regraPreco);
        }
    }

    /** {@code acrescimo} por unidade; {@code descricao} vai para a observação do item (cozinha e pré-conta). */
    public record Selecao(BigDecimal acrescimo, String descricao) {
        public static final Selecao NENHUMA = new Selecao(BigDecimal.ZERO, "");

        /** Há escolha a registrar, mesmo sem preço: o item fica em linha própria. */
        public boolean escolhida() {
            return acrescimo.signum() > 0 || !descricao.isEmpty();
        }

        /** Texto como cabe na coluna; nulo se não há. */
        public String textoGravavel() {
            if (descricao.isEmpty()) return null;
            return descricao.length() > 255 ? descricao.substring(0, 255) : descricao;
        }
    }

    private final ErpSincronizacaoClient erp;
    private final JdbcTemplate jdbc;
    private final Long filialId;
    private final ObjectMapper json = new ObjectMapper();

    public OpcaoProdutoService(ErpSincronizacaoClient erp, JdbcTemplate jdbc,
                               @Value("${cactus.pdv.sync.loja-id:}") String filialId) {
        this.erp = erp;
        this.jdbc = jdbc;
        this.filialId = filialId == null || filialId.isBlank() ? null : Long.valueOf(filialId.trim());
    }

    public boolean configurado() {
        return filialId != null && erp.configurado();
    }

    /** Chamada de rede (fora da thread da tela). Substitui a cópia local; se o ERP falhar, a cópia fica. */
    @Transactional
    public void atualizar() {
        JsonNode lista = erp.get("/api/v1/sync/opcoes-loja", Map.of("lojaId", filialId));
        if (!lista.isArray()) {
            throw new IllegalStateException("Resposta de opções inválida");
        }
        jdbc.update("DELETE FROM OPCAO_CATALOGO");
        for (JsonNode p : lista) {
            jdbc.update("INSERT INTO OPCAO_CATALOGO (ID_ERP_PRODUTO, GRUPOS) VALUES (?, ?)",
                    p.path("produtoErpId").asLong(), p.path("grupos").toString());
        }
    }

    public List<Grupo> grupos(Long idProdutoLocal) {
        List<String> gravado = jdbc.queryForList("SELECT c.GRUPOS FROM OPCAO_CATALOGO c "
                + "JOIN PRODUTO p ON p.ID_ERP = c.ID_ERP_PRODUTO WHERE p.ID = ?", String.class, idProdutoLocal);
        return gravado.isEmpty() ? List.of() : ler(gravado.get(0));
    }

    List<Grupo> ler(String texto) {
        try {
            List<Grupo> grupos = new ArrayList<>();
            for (JsonNode g : json.readTree(texto)) {
                List<Opcao> opcoes = new ArrayList<>();
                for (JsonNode o : g.path("opcoes")) {
                    opcoes.add(new Opcao(o.path("nome").asText(), new BigDecimal(o.path("preco").asText("0"))));
                }
                if (!opcoes.isEmpty()) {
                    grupos.add(new Grupo(g.path("nome").asText(), g.path("minEscolhas").asInt(),
                            g.path("maxEscolhas").asInt(), g.path("regraPreco").asText(), opcoes));
                }
            }
            return grupos;
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Opções gravadas inválidas", e);
        }
    }

    /** "1,3" ou "1 3" vira as opções escolhidas do grupo, respeitando mínimo e máximo. */
    public static List<Opcao> escolher(Grupo grupo, String digitado) {
        Set<Integer> numeros = new LinkedHashSet<>();
        for (String parte : (digitado == null ? "" : digitado).split("[^0-9]+")) {
            if (parte.isEmpty()) continue;
            int n = parte.length() > 3 ? 0 : Integer.parseInt(parte);
            if (n < 1 || n > grupo.opcoes().size()) {
                throw new IllegalArgumentException("Opção " + parte + " não existe.");
            }
            numeros.add(n);
        }
        if (numeros.size() < grupo.min() || numeros.size() > grupo.max()) {
            throw new IllegalArgumentException(grupo.min() == grupo.max()
                    ? "Escolha " + grupo.min() + " em " + grupo.nome() + "."
                    : "Escolha de " + grupo.min() + " a " + grupo.max() + " em " + grupo.nome() + ".");
        }
        return numeros.stream().map(n -> grupo.opcoes().get(n - 1)).toList();
    }

    /** Mesma conta da loja: SOMA soma os preços; MAIOR cobra só o mais caro (meio a meio). */
    public static Selecao montar(List<Grupo> grupos, List<List<Opcao>> escolhas) {
        BigDecimal acrescimo = BigDecimal.ZERO;
        List<String> textos = new ArrayList<>();
        for (int i = 0; i < grupos.size(); i++) {
            Grupo grupo = grupos.get(i);
            List<Opcao> escolhidas = escolhas.get(i);
            if (escolhidas.isEmpty()) continue;
            var precos = escolhidas.stream().map(Opcao::preco);
            acrescimo = acrescimo.add(grupo.cobraSoOMaior()
                    ? precos.max(BigDecimal::compareTo).orElse(BigDecimal.ZERO)
                    : precos.reduce(BigDecimal.ZERO, BigDecimal::add));
            String fracao = grupo.cobraSoOMaior() && escolhidas.size() > 1 ? "1/" + escolhidas.size() + " " : "";
            textos.add(grupo.nome() + ": "
                    + String.join(", ", escolhidas.stream().map(o -> fracao + o.nome()).toList()));
        }
        return new Selecao(acrescimo, String.join("; ", textos));
    }
}
