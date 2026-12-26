package br.com.cactusdigital.erp.agentes.copiloto;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Consultas pré-definidas do "Pergunte ao estoque". Mesmas regras de {@link FerramentasErp}: só GET, com o token de quem
 * perguntou, sem URL nem SQL escolhidos pelo modelo. Devolvem texto curto, sem dado pessoal, que serve ao modelo e à
 * resposta por regras.
 */
public class FerramentasEstoque {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final int MAXIMO_LINHAS = 20;

    private final RestClient estoque;
    private final RestClient cadastro;
    private final RestClient bi;
    private final Long empresaId;
    private final List<String> usadas = new ArrayList<>();

    public FerramentasEstoque(RestClient estoque, RestClient cadastro, RestClient bi, Long empresaId) {
        this.estoque = estoque;
        this.cadastro = cadastro;
        this.bi = bi;
        this.empresaId = empresaId;
    }

    public List<String> usadas() {
        return List.copyOf(usadas);
    }

    @Tool(description = "Saldo e quantidade disponível (saldo menos reservas e bloqueios) de um produto, por depósito.")
    public String saldoProduto(@ToolParam(description = "Nome ou parte do nome do produto") String nome) {
        return consultar("saldoProduto", () -> {
            if (nome == null || nome.isBlank()) {
                return "Informe o nome do produto.";
            }
            JsonNode produtos = ler(cadastro, "/api/v1/produtos?nome={n}&size=5&sort=nome,asc", nome.trim()).path("content");
            List<String> linhas = new ArrayList<>();
            for (JsonNode produto : produtos) {
                JsonNode saldos = ler(estoque, "/api/v1/saldos?produtoId={id}&size=20", produto.path("id").asLong()).path("content");
                String prefixo = produto.path("nome").asString("") + ": ";
                if (saldos.isEmpty()) {
                    linhas.add(prefixo + "sem saldo registrado");
                }
                for (JsonNode s : saldos) {
                    linhas.add(prefixo + s.path("depositoNome").asString("depósito") + ", saldo " + numero(s, "quantidade")
                            + ", disponível " + numero(s, "quantidadeDisponivel"));
                }
            }
            return juntar(linhas, "Nenhum produto encontrado com esse nome.");
        });
    }

    @Tool(description = "Produtos no ponto de pedido ou abaixo dele, por depósito, com a quantidade sugerida de compra.")
    public String pontoDePedido() {
        return consultar("pontoDePedido", () -> {
            List<String> linhas = new ArrayList<>();
            for (JsonNode r : ler(estoque, "/api/v1/pontos-reposicao/reposicao?empresaId={e}", empresaId)) {
                linhas.add(r.path("produtoNome").asString("") + " (" + r.path("depositoNome").asString("") + "): disponível "
                        + numero(r, "quantidadeDisponivel") + ", ponto de pedido " + numero(r, "pontoPedido")
                        + ", sugerido comprar " + numero(r, "quantidadeSugerida"));
            }
            return juntar(linhas, "Nenhum produto no ponto de pedido.");
        });
    }

    @Tool(description = "Produtos mais vendidos nos últimos N dias (os 10 maiores em valor).")
    public String maisVendidos(@ToolParam(required = false, description = "Quantos dias para trás (padrão 30)") Integer dias) {
        return consultar("maisVendidos", () -> {
            int periodo = dias == null || dias < 1 ? 30 : Math.min(dias, 365);
            LocalDate hoje = LocalDate.now();
            JsonNode itens = ler(bi, "/api/v1/indicadores/faturamento/por-produto?dataInicio={i}&dataFim={f}&empresaId={e}&size=10",
                    hoje.minusDays(periodo), hoje, empresaId).path("itens").path("content");
            List<String> linhas = new ArrayList<>();
            for (JsonNode i : itens) {
                linhas.add(i.path("nome").asString("") + ": " + numero(i, "quantidadeItens") + " unidades, R$ " + numero(i, "valor"));
            }
            return juntar(linhas, "Sem vendas nos últimos " + periodo + " dias.");
        });
    }

    @Tool(description = "Lotes vencidos nos últimos 30 dias ou que vencem nos próximos N dias.")
    public String vencimentos(@ToolParam(required = false, description = "Quantos dias à frente (padrão 30)") Integer dias) {
        return consultar("vencimentos", () -> {
            int horizonte = dias == null || dias < 1 ? 30 : Math.min(dias, 365);
            LocalDate inicio = LocalDate.now().minusDays(30);
            LocalDate fim = LocalDate.now().plusDays(horizonte);
            List<JsonNode> noPeriodo = new ArrayList<>();
            // não há consulta geral de vencimento no estoque: varre os lotes em ordem de validade até passar do período
            for (int pagina = 0; pagina < 10; pagina++) {
                JsonNode lotes = ler(estoque, "/api/v1/lotes?page={p}&size=200&sort=dataValidade,desc", pagina).path("content");
                boolean acabou = lotes.size() < 200;
                for (JsonNode l : lotes) {
                    String validade = l.path("dataValidade").asString("");
                    if (validade.isBlank()) {
                        continue;
                    }
                    LocalDate data = LocalDate.parse(validade);
                    if (data.isBefore(inicio)) {
                        acabou = true;
                    } else if (!data.isAfter(fim)) {
                        noPeriodo.add(l);
                    }
                }
                if (acabou) {
                    break;
                }
            }
            List<String> linhas = new ArrayList<>();
            // do mais próximo de vencer para o mais distante
            for (JsonNode l : noPeriodo.reversed().stream().limit(MAXIMO_LINHAS).toList()) {
                String produto = ler(cadastro, "/api/v1/produtos/{id}", l.path("produtoId").asLong()).path("nome").asString("");
                linhas.add(produto + ", lote " + l.path("codigo").asString("") + ": validade " + l.path("dataValidade").asString(""));
            }
            String texto = juntar(linhas, "Nenhum lote vencendo nesse período.");
            return noPeriodo.size() > MAXIMO_LINHAS ? texto + "\n(mostrando " + MAXIMO_LINHAS + " de " + noPeriodo.size() + ")" : texto;
        });
    }

    private String consultar(String ferramenta, Supplier<String> consulta) {
        usadas.add(ferramenta);
        try {
            return FerramentasErp.limitar(consulta.get());
        } catch (RestClientResponseException e) {
            return e.getStatusCode().value() == 403 ? "O usuário não tem permissão para consultar estes dados."
                    : "A consulta falhou (HTTP " + e.getStatusCode().value() + ").";
        } catch (RuntimeException e) {
            return "O serviço de dados não respondeu.";
        }
    }

    private static JsonNode ler(RestClient cliente, String uri, Object... variaveis) {
        return JSON.readTree(cliente.get().uri(uri, variaveis).retrieve().body(String.class));
    }

    private static String numero(JsonNode no, String campo) {
        return no.path(campo).isNumber() ? no.path(campo).decimalValue().stripTrailingZeros().toPlainString().replace('.', ',') : "-";
    }

    private static String juntar(List<String> linhas, String vazio) {
        if (linhas.isEmpty()) {
            return vazio;
        }
        String texto = String.join("\n", linhas.subList(0, Math.min(linhas.size(), MAXIMO_LINHAS)));
        return linhas.size() > MAXIMO_LINHAS ? texto + "\n(mostrando " + MAXIMO_LINHAS + " de " + linhas.size() + ")" : texto;
    }
}
