package br.com.cactusdigital.erp.agentes.imagem;

/** Validação de GTIN (EAN-8/12/13/14) pelo dígito verificador: GTIN inválido não vai para consulta externa. */
public final class Gtin {

    private Gtin() {
    }

    public static boolean valido(String gtin) {
        if (gtin == null) {
            return false;
        }
        String g = gtin.trim();
        if (!g.matches("\\d{8}|\\d{12}|\\d{13}|\\d{14}") || g.chars().allMatch(c -> c == '0')) {
            return false;
        }
        int soma = 0;
        for (int i = g.length() - 2, peso = 3; i >= 0; i--, peso = peso == 3 ? 1 : 3) {
            soma += (g.charAt(i) - '0') * peso;
        }
        int digito = (10 - soma % 10) % 10;
        return digito == g.charAt(g.length() - 1) - '0';
    }
}
