package br.com.cactusdigital.erp.agentes.imagem;

import br.com.cactusdigital.erp.agentes.cliente.ProdutoCadastro;
import br.com.cactusdigital.erp.agentes.llm.JsonDoModelo;
import br.com.cactusdigital.erp.agentes.llm.ModeloLinguagem;
import br.com.cactusdigital.erp.agentes.llm.RespostaModelo;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/**
 * Pede ao modelo com visão que confira se a foto é MESMO o produto (marca, sabor, tamanho) e se serve para PDV
 * (um produto só, sem marca d'água, sem mão/pessoa). Resposta que não vem como JSON válido = confiança zero: o modelo
 * nunca aprova por omissão.
 */
@Component
public class AvaliadorImagem {

    static final String SISTEMA = "Você confere fotos de produtos de varejo para um sistema de ponto de venda. "
            + "Responda SOMENTE com um objeto JSON, sem texto fora dele.";

    public record Avaliacao(boolean corresponde, BigDecimal confianca, List<String> problemas, String motivo, boolean avaliadaPeloModelo) {

        static Avaliacao semOpiniao(String motivo) {
            return new Avaliacao(false, BigDecimal.ZERO, List.of(), motivo, false);
        }
    }

    public Avaliacao avaliar(ModeloLinguagem modelo, ProdutoCadastro produto, CandidataImagem candidata, byte[] jpeg) {
        String usuario = """
                Produto cadastrado: "%s"
                Marca: %s
                Unidade: %s
                O que a fonte diz que a foto é: "%s" (marca: %s)

                Olhe a imagem e responda este JSON:
                {"corresponde": true|false, "confianca": número de 0 a 1,
                 "problemas": [lista de strings, vazia se não houver: "marca_diferente","sabor_ou_variante_diferente","tamanho_diferente","varios_produtos","marca_dagua","mao_ou_pessoa","imagem_ruim","nao_e_produto"],
                 "motivo": "uma frase"}
                %s
                """.formatted(valor(produto.descricaoPdv() != null ? produto.descricaoPdv() : produto.nome()),
                valor(produto.produtoMarcaNome()), valor(produto.produtoUnidadeSigla()), valor(candidata.nomeNaFonte()), valor(candidata.marcaNaFonte()),
                regra(candidata));
        RespostaModelo resposta = modelo.responderComImagem(SISTEMA, usuario, jpeg, "image/jpeg");
        return interpretar(resposta.texto(), candidata.porGtin());
    }

    /**
     * Achada pelo código de barras, a identidade do produto já está confirmada pela fonte: a marca do cadastro interno pode
     * ser outra (cadastro genérico, marca própria) e não pode reprovar a foto. Achada só pelo nome, marca e tipo têm de bater.
     */
    static String regra(CandidataImagem candidata) {
        if (candidata.porGtin()) {
            return "A fonte confirmou o produto pelo CÓDIGO DE BARRAS, então a marca do cadastro pode ser diferente da da imagem e isso NÃO é problema. "
                    + "\"corresponde\" é true se a imagem mostra o mesmo TIPO de produto descrito no cadastro (ex.: refrigerante, arroz, detergente) "
                    + "e serve para PDV (um produto só, sem marca d'água, sem pessoa). Na dúvida sobre o tipo, false.";
        }
        return "\"corresponde\" só é true se a marca e o tipo do produto da imagem forem os do cadastro. Na dúvida, false.";
    }

    static Avaliacao interpretar(String texto) {
        return interpretar(texto, false);
    }

    /** @param ignorarMarca true quando a fonte confirmou por GTIN: "marca_diferente" não conta como problema */
    static Avaliacao interpretar(String texto, boolean ignorarMarca) {
        return JsonDoModelo.extrair(texto).map(no -> de(no, ignorarMarca))
                .orElseGet(() -> Avaliacao.semOpiniao("O modelo não devolveu uma avaliação válida"));
    }

    private static Avaliacao de(JsonNode no, boolean ignorarMarca) {
        boolean corresponde = no.path("corresponde").asBoolean(false);
        double confianca = Math.max(0, Math.min(1, no.path("confianca").asDouble(0)));
        List<String> problemas = new ArrayList<>();
        for (JsonNode p : no.path("problemas")) {
            String problema = p.asString("");
            if (!(ignorarMarca && "marca_diferente".equals(problema))) {
                problemas.add(problema);
            }
        }
        if (!problemas.isEmpty()) {
            confianca = Math.min(confianca, 0.6); // qualquer problema apontado tira a foto da automação
        }
        if (!corresponde) {
            confianca = Math.min(confianca, 0.3);
        }
        return new Avaliacao(corresponde, BigDecimal.valueOf(confianca).setScale(3, RoundingMode.HALF_UP), problemas,
                no.path("motivo").asString(""), true);
    }

    private static String valor(String v) {
        return v == null || v.isBlank() ? "(não informado)" : v;
    }
}
