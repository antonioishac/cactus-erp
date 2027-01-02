package br.com.cactusdigital.erp.common.text;

import java.util.Locale;

/** CPF e CNPJ (inclusive o alfanumérico da IN RFB 2.229/2024): normalização e dígitos verificadores. */
public final class Documento {

    private Documento() {
    }

    /** Sem pontuação e em maiúsculas; {@code null} continua {@code null}. */
    public static String normalizar(String documento) {
        return documento == null ? null : documento.replaceAll("[.\\-/\\s]", "").toUpperCase(Locale.ROOT);
    }

    public static boolean cpfValido(String cpf) {
        if (cpf == null || !cpf.matches("\\d{11}") || repetido(cpf)) {
            return false;
        }
        for (int tamanho = 9; tamanho <= 10; tamanho++) {
            int soma = 0;
            for (int i = 0; i < tamanho; i++) {
                soma += (cpf.charAt(i) - '0') * (tamanho + 1 - i);
            }
            if ((soma * 10) % 11 % 10 != cpf.charAt(tamanho) - '0') {
                return false;
            }
        }
        return true;
    }

    /** 12 posições alfanuméricas (valor = código ASCII - 48) e 2 dígitos verificadores numéricos. */
    public static boolean cnpjValido(String cnpj) {
        if (cnpj == null || !cnpj.matches("[0-9A-Z]{12}\\d{2}") || repetido(cnpj)) {
            return false;
        }
        for (int tamanho = 12; tamanho <= 13; tamanho++) {
            int soma = 0;
            for (int i = 0, peso = tamanho - 7; i < tamanho; i++, peso = peso == 2 ? 9 : peso - 1) {
                soma += (cnpj.charAt(i) - '0') * peso;
            }
            int digito = soma % 11 < 2 ? 0 : 11 - soma % 11;
            if (digito != cnpj.charAt(tamanho) - '0') {
                return false;
            }
        }
        return true;
    }

    private static boolean repetido(String valor) {
        return valor.chars().distinct().count() == 1;
    }
}
