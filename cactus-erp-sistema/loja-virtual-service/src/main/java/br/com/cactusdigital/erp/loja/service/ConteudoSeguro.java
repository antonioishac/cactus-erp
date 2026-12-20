package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.loja.exception.LojaVirtualErrorCode;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Saneamento do que o lojista digita e o storefront publica: CSS próprio . */
final class ConteudoSeguro {

    private static final Pattern COMENTARIO = Pattern.compile("/\\*.*?\\*/", Pattern.DOTALL);
    private static final Pattern URL_CSS = Pattern.compile("url\\(\\s*['\"]?([^)'\"]*)", Pattern.CASE_INSENSITIVE);
    private static final List<String> PROIBIDOS_CSS = List.of("<", ">", "@import", "@charset", "expression(", "javascript:",
            "vbscript:", "behavior", "-moz-binding", "\\", "&#");

    private ConteudoSeguro() {
    }

    /** Remove comentários e recusa o que pode executar código ou carregar recurso fora de https. */
    static String css(String css) {
        if (css == null || css.isBlank()) {
            return null;
        }
        String limpo = COMENTARIO.matcher(css).replaceAll("").trim();
        String minusculo = limpo.toLowerCase(Locale.ROOT);
        for (String proibido : PROIBIDOS_CSS) {
            if (minusculo.contains(proibido)) {
                throw new BusinessException(LojaVirtualErrorCode.TEMA_CSS_INVALIDO,
                        "O CSS personalizado contém um trecho não permitido: " + proibido);
            }
        }
        Matcher m = URL_CSS.matcher(limpo);
        while (m.find()) {
            String destino = m.group(1).trim().toLowerCase(Locale.ROOT);
            if (!destino.startsWith("https://") && !(destino.startsWith("/") && !destino.startsWith("//"))) {
                throw new BusinessException(LojaVirtualErrorCode.TEMA_CSS_INVALIDO,
                        "No CSS personalizado, url() só aceita https ou caminho interno");
            }
        }
        return limpo.isEmpty() ? null : limpo;
    }

}
