package br.com.cactusdigital.erp.fiscal.service;

/** Máscaras de impressão. Valor fora do tamanho esperado sai como veio. */
final class MascaraDocumento {

    private MascaraDocumento() {
    }

    /** CNPJ (inclusive o alfanumérico) ou CPF, pelo tamanho. */
    static String documento(String valor) {
        if (valor == null) {
            return null;
        }
        String limpo = valor.replaceAll("[^0-9A-Za-z]", "").toUpperCase();
        if (limpo.length() == 14) {
            return limpo.replaceFirst("(.{2})(.{3})(.{3})(.{4})(.{2})", "$1.$2.$3/$4-$5");
        }
        if (limpo.matches("\\d{11}")) {
            return limpo.replaceFirst("(.{3})(.{3})(.{3})(.{2})", "$1.$2.$3-$4");
        }
        return valor;
    }

    static String cep(String valor) {
        String digitos = valor == null ? "" : valor.replaceAll("\\D", "");
        return digitos.length() == 8 ? digitos.substring(0, 5) + "-" + digitos.substring(5) : valor;
    }

    /** O formato da IE varia por UF; só o de São Paulo é mascarado. */
    static String inscricaoEstadual(String valor, String uf) {
        return "SP".equalsIgnoreCase(uf) && valor != null && valor.matches("\\d{12}")
                ? valor.replaceFirst("(.{3})(.{3})(.{3})(.{3})", "$1.$2.$3.$4")
                : valor;
    }
}
