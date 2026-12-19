package br.com.cactusdigital.erp.agentes.copiloto;

import java.util.ArrayList;
import java.util.List;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * Ferramentas que o "Pergunte ao ERP" oferece ao modelo. Regras que não mudam:
 * <ul>
 *   <li>só leitura (GET), nunca escrita;</li>
 *   <li>cada chamada leva o token do PRÓPRIO usuário que perguntou: o serviço de destino aplica a permissão e a empresa dele,
 *       então o copiloto nunca enxerga mais do que a pessoa enxergaria nas telas;</li>
 *   <li>o modelo escolhe a ferramenta e os parâmetros, não a URL: não há consulta livre nem SQL.</li>
 * </ul>
 * Uma instância por pergunta (guarda o cliente com o token do usuário e as ferramentas usadas).
 */
public class FerramentasErp {

    static final int LIMITE_RESULTADO = 6000;

    private final RestClient bi;
    private final Long empresaId;
    private final List<String> usadas = new ArrayList<>();

    public FerramentasErp(RestClient bi, Long empresaId) {
        this.bi = bi;
        this.empresaId = empresaId;
    }

    public List<String> usadas() {
        return List.copyOf(usadas);
    }

    @Tool(description = "Faturamento (vendas) de um período comparado com o período imediatamente anterior de mesma duração: "
            + "quantidade de vendas, valor bruto, líquido, ticket médio e a variação percentual. "
            + "Use para perguntas como 'quanto vendi este mês em relação ao mês passado'.")
    public String faturamentoComparativo(
            @ToolParam(description = "Data inicial no formato AAAA-MM-DD") String dataInicio,
            @ToolParam(description = "Data final no formato AAAA-MM-DD") String dataFim,
            @ToolParam(required = false, description = "Canal: PDV (balcão) ou B2B. Vazio = todos") String canal) {
        return consultar("faturamentoComparativo", "/api/v1/indicadores/faturamento/comparativo",
                "dataInicio", dataInicio, "dataFim", dataFim, "canal", canal);
    }

    @Tool(description = "Ranking de faturamento do período por produto, vendedor ou forma de pagamento (os 10 maiores), "
            + "com a variação contra o período anterior. Use para 'quais produtos mais vendem', 'melhor vendedor', 'como o cliente paga'.")
    public String rankingFaturamento(
            @ToolParam(description = "Dimensão: PRODUTO, VENDEDOR ou FORMA_PAGAMENTO") String dimensao,
            @ToolParam(description = "Data inicial no formato AAAA-MM-DD") String dataInicio,
            @ToolParam(description = "Data final no formato AAAA-MM-DD") String dataFim,
            @ToolParam(required = false, description = "Canal: PDV ou B2B. Vazio = todos") String canal) {
        String caminho = switch (dimensao == null ? "" : dimensao.trim().toUpperCase()) {
            case "PRODUTO" -> "por-produto";
            case "VENDEDOR" -> "por-vendedor";
            case "FORMA_PAGAMENTO" -> "por-forma-pagamento";
            default -> null;
        };
        if (caminho == null) {
            usadas.add("rankingFaturamento");
            return "Dimensão inválida: use PRODUTO, VENDEDOR ou FORMA_PAGAMENTO.";
        }
        return consultar("rankingFaturamento", "/api/v1/indicadores/faturamento/" + caminho,
                "dataInicio", dataInicio, "dataFim", dataFim, "canal", canal, "comparar", "true", "size", "10");
    }

    @Tool(description = "Valor do estoque (quantidade, custo médio e valor total por produto e depósito) na data de referência.")
    public String valorEstoque(@ToolParam(required = false, description = "Data AAAA-MM-DD; vazio = última disponível") String dataReferencia) {
        return consultar("valorEstoque", "/api/v1/indicadores/estoque-valor", "dataReferencia", dataReferencia, "size", "30");
    }

    @Tool(description = "Total comprado por fornecedor (quantidade de pedidos e valor) em um mês.")
    public String comprasPorFornecedor(@ToolParam(required = false, description = "Mês no formato AAAA-MM; vazio = mês atual") String anoMes) {
        return consultar("comprasPorFornecedor", "/api/v1/indicadores/compras-fornecedor", "anoMes", anoMes, "size", "20");
    }

    private String consultar(String ferramenta, String caminho, String... parametros) {
        usadas.add(ferramenta);
        try {
            String resposta = bi.get().uri(uri -> {
                uri.path(caminho);
                for (int i = 0; i < parametros.length; i += 2) {
                    String valor = parametros[i + 1];
                    if (valor != null && !valor.isBlank()) {
                        uri.queryParam(parametros[i], valor.trim());
                    }
                }
                if (empresaId != null && !caminho.contains("estoque") && !caminho.contains("compras")) {
                    uri.queryParam("empresaId", empresaId);
                }
                return uri.build();
            }).retrieve().body(String.class);
            return limitar(resposta);
        } catch (RestClientResponseException e) {
            if (e.getStatusCode().value() == 403) {
                return "O usuário não tem permissão para consultar estes dados.";
            }
            return "A consulta falhou (HTTP " + e.getStatusCode().value() + ").";
        } catch (RuntimeException e) {
            return "O serviço de dados não respondeu.";
        }
    }

    static String limitar(String texto) {
        if (texto == null) {
            return "";
        }
        return texto.length() <= LIMITE_RESULTADO ? texto : texto.substring(0, LIMITE_RESULTADO) + "…(resultado cortado)";
    }
}
