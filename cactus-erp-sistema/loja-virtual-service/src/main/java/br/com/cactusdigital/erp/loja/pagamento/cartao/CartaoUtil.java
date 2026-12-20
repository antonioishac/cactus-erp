package br.com.cactusdigital.erp.loja.pagamento.cartao;

import java.time.YearMonth;

/** Validações de cartão que não precisam de gateway: Luhn, bandeira pelo BIN, validade e tamanho do CVV. */
public final class CartaoUtil {

    private CartaoUtil() {
    }

    public static String apenasDigitos(String numero) {
        return numero == null ? "" : numero.replaceAll("\\D", "");
    }

    public static boolean luhnValido(String numero) {
        String d = apenasDigitos(numero);
        if (d.length() < 13 || d.length() > 19) {
            return false;
        }
        int soma = 0;
        boolean dobra = false;
        for (int i = d.length() - 1; i >= 0; i--) {
            int n = d.charAt(i) - '0';
            if (dobra) {
                n *= 2;
                if (n > 9) {
                    n -= 9;
                }
            }
            soma += n;
            dobra = !dobra;
        }
        return soma % 10 == 0;
    }

    /** Bandeira pelo prefixo (BIN): ELO e HIPERCARD antes das genéricas, que as sobrepõem. */
    public static String bandeira(String numero) {
        String d = apenasDigitos(numero);
        if (d.length() < 6) {
            return "DESCONHECIDA";
        }
        int p4 = Integer.parseInt(d.substring(0, 4));
        int p6 = Integer.parseInt(d.substring(0, 6));
        if (d.startsWith("606282") || d.startsWith("3841")) {
            return "HIPERCARD";
        }
        if (p6 == 636368 || p6 == 438935 || p6 == 504175 || p6 == 451416 || p6 == 636297 || p6 == 506699
                || (p4 >= 5067 && p4 <= 5067) || p4 == 4576 || p4 == 4011 || (p6 >= 650031 && p6 <= 650051)
                || (p6 >= 650405 && p6 <= 650439) || (p6 >= 650485 && p6 <= 650538) || (p6 >= 650541 && p6 <= 650598)
                || (p6 >= 650700 && p6 <= 650718) || (p6 >= 650720 && p6 <= 650727) || (p6 >= 650901 && p6 <= 650978)
                || (p6 >= 651652 && p6 <= 651679) || (p6 >= 655000 && p6 <= 655019) || (p6 >= 655021 && p6 <= 655058)) {
            return "ELO";
        }
        if (d.startsWith("34") || d.startsWith("37")) {
            return "AMEX";
        }
        if (d.startsWith("4")) {
            return "VISA";
        }
        int p2 = Integer.parseInt(d.substring(0, 2));
        if ((p2 >= 51 && p2 <= 55) || (p4 >= 2221 && p4 <= 2720)) {
            return "MASTERCARD";
        }
        return "DESCONHECIDA";
    }

    public static boolean validadeValida(int mes, int ano, YearMonth hoje) {
        if (mes < 1 || mes > 12) {
            return false;
        }
        int anoCompleto = ano < 100 ? 2000 + ano : ano;
        YearMonth validade = YearMonth.of(anoCompleto, mes);
        return !validade.isBefore(hoje) && validade.isBefore(hoje.plusYears(21));
    }

    public static boolean cvvValido(String cvv, String bandeira) {
        if (cvv == null || !cvv.matches("\\d{3,4}")) {
            return false;
        }
        return "AMEX".equals(bandeira) ? cvv.length() == 4 : cvv.length() == 3;
    }
}
