package br.com.cactuserp.pdv.config.log;

import java.util.regex.Pattern;

/**
 * Tira dos logs o que não pode ficar gravado em arquivo que viaja para o suporte: CPF/CNPJ, número de cartão, senha,
 * token e segredos. Usado pelo Logback ({@link MascaraDadosConverter}) e pelo pacote de diagnóstico.
 */
public final class MascaraDados {

    private static final Pattern CAMPO_SENSIVEL = Pattern.compile(
            "(?i)(senha|password|passwd|secret|client[-_]?secret|token|authorization|cvv|pan|cartao|numeroCartao)(\\s*[=:]\\s*\"?)([^\\s,;\"&}]+)");
    private static final Pattern BEARER = Pattern.compile("(?i)(bearer\\s+)[A-Za-z0-9._\\-]+");
    private static final Pattern JWT = Pattern.compile("eyJ[A-Za-z0-9_\\-]{8,}\\.[A-Za-z0-9_\\-]{8,}\\.[A-Za-z0-9_\\-]{8,}");
    private static final Pattern CPF_FORMATADO = Pattern.compile("\\b(\\d{3})\\.(\\d{3})\\.(\\d{3})-(\\d{2})\\b");
    private static final Pattern CNPJ_FORMATADO = Pattern.compile("\\b(\\d{2})\\.(\\d{3})\\.(\\d{3})/(\\d{4})-(\\d{2})\\b");
    private static final Pattern CPF_CNPJ_ROTULADO = Pattern.compile("(?i)(cpf|cnpj|cpfCnpj|documento)(\\s*[=:]\\s*\"?)(\\d{11}|\\d{14})\\b");
    private static final Pattern CARTAO = Pattern.compile("\\b(\\d{4})[ -]?(\\d{4})[ -]?(\\d{4})[ -]?(\\d{1,7})\\b");

    private MascaraDados() {
    }

    public static String aplicar(String texto) {
        if (texto == null || texto.isEmpty()) {
            return texto;
        }
        String r = JWT.matcher(texto).replaceAll("***jwt***");
        r = BEARER.matcher(r).replaceAll("$1***");
        r = CAMPO_SENSIVEL.matcher(r).replaceAll("$1$2***");
        r = CNPJ_FORMATADO.matcher(r).replaceAll("**.***.***/****-$5");
        r = CPF_FORMATADO.matcher(r).replaceAll("***.***.***-$4");
        r = CPF_CNPJ_ROTULADO.matcher(r).replaceAll(m -> {
            String doc = m.group(3);
            return m.group(1) + m.group(2) + "*".repeat(doc.length() - 2) + doc.substring(doc.length() - 2);
        });
        r = CARTAO.matcher(r).replaceAll(m -> {
            String todo = m.group().replaceAll("[ -]", "");
            return todo.length() >= 13 ? "****" + todo.substring(todo.length() - 4) : m.group();
        });
        return r;
    }
}
