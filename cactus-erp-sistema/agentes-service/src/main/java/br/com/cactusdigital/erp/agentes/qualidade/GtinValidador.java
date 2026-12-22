package br.com.cactusdigital.erp.agentes.qualidade;

/** Validação de GTIN (GS1): 8, 12, 13 ou 14 dígitos com dígito verificador módulo 10. */
public final class GtinValidador {

    private GtinValidador() {
    }

    /** Só dígitos; qualquer outro caractere (espaço, ponto, hífen, letra) torna o GTIN inválido. */
    public static boolean valido(String gtin) {
        if (gtin == null || !gtin.matches("\\d{8}|\\d{12,14}")) {
            return false;
        }
        return digitoVerificador(gtin.substring(0, gtin.length() - 1)) == gtin.charAt(gtin.length() - 1) - '0';
    }

    /** Dígito verificador esperado para o corpo (GTIN sem o último dígito). */
    public static int digitoVerificador(String corpo) {
        int soma = 0;
        boolean peso3 = true;
        for (int i = corpo.length() - 1; i >= 0; i--) {
            soma += (corpo.charAt(i) - '0') * (peso3 ? 3 : 1);
            peso3 = !peso3;
        }
        return (10 - soma % 10) % 10;
    }

    /** Remove separadores comuns (espaço, ponto, hífen); devolve o texto só com dígitos se sobrar algo, senão o original. */
    public static String limpar(String gtin) {
        return gtin == null ? null : gtin.replaceAll("[\\s.\\-]", "");
    }
}
