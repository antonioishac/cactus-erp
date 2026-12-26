package br.com.cactuserp.pdv.service;

import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** "Tem em outra loja?": consulta online ao ERP; sem ERP devolve só a mensagem, nunca erro. */
@Service
public class OutrasLojasService {

    private static final Logger LOGGER = LoggerFactory.getLogger(OutrasLojasService.class);

    private final ErpSincronizacaoClient client;
    private final JdbcTemplate jdbc;
    private final Long lojaId;

    public OutrasLojasService(ErpSincronizacaoClient client, JdbcTemplate jdbc,
                              @Value("${cactus.pdv.sync.loja-id:}") Long lojaId) {
        this.client = client;
        this.jdbc = jdbc;
        this.lojaId = lojaId;
    }

    public boolean disponivel() {
        return client.configurado() && lojaId != null;
    }

    /** Endereços do produto nos depósitos desta loja. Bloqueia (rede): chamar fora da thread da UI. */
    public List<String> localizar(Long idProdutoLocal) {
        try {
            List<Long> idsErp = jdbc.queryForList("SELECT ID_ERP FROM PRODUTO WHERE ID = ?", Long.class, idProdutoLocal);
            if (idsErp.isEmpty() || idsErp.get(0) == null) {
                return List.of("Produto não veio do ERP");
            }
            List<String> linhas = new ArrayList<>();
            for (JsonNode local : client.get("/api/v1/sync/saldos/localizacao",
                    Map.of("lojaId", lojaId, "produtoId", idsErp.get(0)))) {
                linhas.add(local.path("depositoNome").asText() + ": " + local.path("codigo").asText());
            }
            return linhas.isEmpty() ? List.of("Produto sem endereço cadastrado") : linhas;
        } catch (RuntimeException ex) {
            LOGGER.warn("Consulta de localização falhou: {}", ex.getMessage());
            return List.of("Sem conexão com o ERP. Tente mais tarde.");
        }
    }

    /** Linhas prontas para a tela. Bloqueia (rede): chamar fora da thread da UI. */
    public List<String> consultar(Long idProdutoLocal) {
        try {
            List<Long> idsErp = jdbc.queryForList("SELECT ID_ERP FROM PRODUTO WHERE ID = ?", Long.class, idProdutoLocal);
            if (idsErp.isEmpty() || idsErp.get(0) == null) {
                return List.of("Produto não veio do ERP");
            }
            JsonNode lojas = client.get("/api/v1/sync/saldos/outras-lojas",
                    Map.of("lojaId", lojaId, "produtoId", idsErp.get(0)));
            NumberFormat quantidade = NumberFormat.getNumberInstance(Locale.forLanguageTag("pt-BR"));
            quantidade.setMaximumFractionDigits(3);
            List<String> linhas = new ArrayList<>();
            for (JsonNode loja : lojas) {
                BigDecimal disponivel = new BigDecimal(loja.path("quantidadeDisponivel").asText("0"));
                if (disponivel.signum() > 0) {
                    linhas.add(loja.path("lojaNome").asText() + ": " + quantidade.format(disponivel));
                }
            }
            return linhas.isEmpty() ? List.of("Nenhuma outra loja tem este produto") : linhas;
        } catch (RuntimeException ex) {
            LOGGER.warn("Consulta de saldo em outras lojas falhou: {}", ex.getMessage());
            return List.of("Sem conexão com o ERP. Tente mais tarde.");
        }
    }
}
