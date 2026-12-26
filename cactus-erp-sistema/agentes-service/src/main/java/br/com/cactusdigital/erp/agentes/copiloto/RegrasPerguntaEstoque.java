package br.com.cactusdigital.erp.agentes.copiloto;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Resposta sem IA: escolhe a consulta por palavras-chave. */
final class RegrasPerguntaEstoque {

    static final String AJUDA = "Sem IA, entendo perguntas sobre: saldo ou disponível de um produto (\"saldo de arroz\"), "
            + "mais vendidos, ponto de pedido e vencimentos (\"o que vence em 15 dias\").";

    private static final Pattern DIAS = Pattern.compile("(\\d{1,3}) *dias");
    private static final Pattern PRODUTO = Pattern.compile(
            "(?:saldo|disponivel|estoque|tenho|temos|tem|restam?) +(?:(?:em estoque|disponivel) +)?(?:de|do|da|dos|das) +(.+)");

    private RegrasPerguntaEstoque() {
    }

    static String responder(String pergunta, FerramentasEstoque ferramentas) {
        String limpa = Normalizer.normalize(pergunta, Normalizer.Form.NFC).replaceAll("[?!. ]+$", "").trim();
        String texto = Normalizer.normalize(limpa, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
        Matcher d = DIAS.matcher(texto);
        Integer dias = d.find() ? Integer.valueOf(d.group(1)) : null;
        if (texto.matches(".*(venc|validade).*")) {
            return ferramentas.vencimentos(dias);
        }
        if (texto.matches(".*(mais vend|vendem mais|vende mais|mais sa).*")) {
            return ferramentas.maisVendidos(dias);
        }
        if (texto.matches(".*(ponto de pedido|repor|reposicao|comprar|acabando|em falta|faltando).*")) {
            return ferramentas.pontoDePedido();
        }
        Matcher p = PRODUTO.matcher(texto);
        if (p.find()) {
            // o nome vai como foi digitado (com acentos), quando os dois textos se alinham
            return ferramentas.saldoProduto(limpa.length() == texto.length() ? limpa.substring(p.start(1)) : p.group(1));
        }
        return AJUDA;
    }
}
