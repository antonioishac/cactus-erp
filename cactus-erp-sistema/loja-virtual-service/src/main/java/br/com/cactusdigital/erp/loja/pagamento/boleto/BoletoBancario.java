package br.com.cactusdigital.erp.loja.pagamento.boleto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * Boleto bancário (padrão FEBRABAN): código de barras de 44 posições e linha digitável de 47, com os dígitos
 * verificadores (módulo 10 por campo da linha, módulo 11 no código de barras geral). Gera e valida.
 */
public final class BoletoBancario {

    private static final LocalDate BASE_FATOR = LocalDate.of(1997, 10, 7);

    private BoletoBancario() {
    }

    public record Emitido(String codigoBarras, String linhaDigitavel, LocalDate vencimento) {
    }

    /**
     * @param banco       código do banco com 3 dígitos
     * @param campoLivre  25 dígitos definidos pelo banco (agência, carteira, nosso número…)
     */
    public static Emitido emitir(String banco, String campoLivre, BigDecimal valor, LocalDate vencimento) {
        if (banco == null || !banco.matches("\\d{3}")) {
            throw new IllegalArgumentException("Banco deve ter 3 dígitos");
        }
        if (campoLivre == null || !campoLivre.matches("\\d{25}")) {
            throw new IllegalArgumentException("Campo livre deve ter 25 dígitos");
        }
        long centavos = valor.movePointRight(2).setScale(0, java.math.RoundingMode.HALF_UP).longValueExact();
        if (centavos <= 0 || centavos > 9_999_999_999L) {
            throw new IllegalArgumentException("Valor fora do limite do boleto");
        }
        String fatorValor = String.format("%04d%010d", fator(vencimento), centavos);
        String semDv = banco + "9" + fatorValor + campoLivre;
        String codigoBarras = semDv.substring(0, 4) + dvGeral(semDv) + semDv.substring(4);
        return new Emitido(codigoBarras, linhaDigitavel(codigoBarras), vencimento);
    }

    /** Fator de vencimento: dias desde 07/10/1997; ao passar de 9999 (22/02/2025) recomeça em 1000. */
    static int fator(LocalDate vencimento) {
        long dias = ChronoUnit.DAYS.between(BASE_FATOR, vencimento);
        if (dias < 1000) {
            throw new IllegalArgumentException("Vencimento anterior ao início do fator");
        }
        return (int) (dias <= 9999 ? dias : 1000 + (dias - 10000) % 9000);
    }

    public static String linhaDigitavel(String codigoBarras) {
        String c1 = codigoBarras.substring(0, 4) + codigoBarras.substring(19, 24);
        String c2 = codigoBarras.substring(24, 34);
        String c3 = codigoBarras.substring(34, 44);
        String c4 = codigoBarras.substring(4, 5);
        String c5 = codigoBarras.substring(5, 19);
        return c1.substring(0, 5) + "." + c1.substring(5) + dvMod10(c1) + " "
                + c2.substring(0, 5) + "." + c2.substring(5) + dvMod10(c2) + " "
                + c3.substring(0, 5) + "." + c3.substring(5) + dvMod10(c3) + " " + c4 + " " + c5;
    }

    /** Valida os 4 dígitos verificadores de uma linha digitável (com ou sem pontuação). */
    public static boolean linhaDigitavelValida(String linha) {
        if (linha == null) {
            return false;
        }
        String d = linha.replaceAll("[\\s.]", "");
        if (!d.matches("\\d{47}")) {
            return false;
        }
        boolean campos = dvMod10(d.substring(0, 9)) == d.charAt(9) - '0'
                && dvMod10(d.substring(10, 20)) == d.charAt(20) - '0'
                && dvMod10(d.substring(21, 31)) == d.charAt(31) - '0';
        if (!campos) {
            return false;
        }
        String barras = codigoBarrasDe(d);
        return barras.length() == 44 && dvGeral(barras.substring(0, 4) + barras.substring(5)) == barras.charAt(4) - '0';
    }

    /** Reconstrói o código de barras (44) a partir dos 47 dígitos da linha digitável (sem pontuação). */
    public static String codigoBarrasDe(String linhaDigitavel) {
        String d = linhaDigitavel.replaceAll("[\\s.]", "");
        return d.substring(0, 4) + d.substring(32, 33) + d.substring(33, 47) + d.substring(4, 9)
                + d.substring(10, 20) + d.substring(21, 31);
    }

    static int dvMod10(String numero) {
        int soma = 0;
        int peso = 2;
        for (int i = numero.length() - 1; i >= 0; i--) {
            int p = (numero.charAt(i) - '0') * peso;
            soma += p > 9 ? p - 9 : p;
            peso = peso == 2 ? 1 : 2;
        }
        return (10 - soma % 10) % 10;
    }

    /** DV geral do código de barras (sem a posição 5): módulo 11, pesos 2..9; 0, 10 e 11 viram 1. */
    static int dvGeral(String semDv) {
        int soma = 0;
        int peso = 2;
        for (int i = semDv.length() - 1; i >= 0; i--) {
            soma += (semDv.charAt(i) - '0') * peso;
            peso = peso == 9 ? 2 : peso + 1;
        }
        int dv = 11 - soma % 11;
        return dv == 0 || dv == 10 || dv == 11 ? 1 : dv;
    }
}
