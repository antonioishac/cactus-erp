package br.com.cactusdigital.erp.loja.pagamento.cartao;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Antifraude simples por regras somadas em um score (0–100+): valor alto, e-mail descartável, várias recusas seguidas
 * no mesmo pedido, parcelamento longo em compra grande e CPF inválido. Score ≥ {@value #LIMITE_RECUSA} recusa;
 * ≥ {@value #LIMITE_ANALISE} segura o pagamento em análise manual; abaixo disso aprova. Sem estado: quem chama
 * informa os fatos ({@link Contexto}), o que torna as regras testáveis.
 */
public final class Antifraude {

    public static final int LIMITE_ANALISE = 40;
    public static final int LIMITE_RECUSA = 80;

    private static final Set<String> DOMINIOS_DESCARTAVEIS = Set.of(
            "mailinator.com", "guerrillamail.com", "10minutemail.com", "tempmail.com", "yopmail.com", "trashmail.com",
            "sharklasers.com", "throwawaymail.com");

    private Antifraude() {
    }

    public record Contexto(BigDecimal valor, BigDecimal limiteAnalise, BigDecimal limiteRecusa, String email, String cpf,
            int parcelas, long recusasRecentes) {
    }

    public enum Decisao {
        APROVAR,
        ANALISAR,
        RECUSAR
    }

    public record Avaliacao(int score, Decisao decisao, List<String> motivos) {

        public String motivosTexto() {
            String t = String.join("; ", motivos);
            return t.length() > 300 ? t.substring(0, 300) : t;
        }
    }

    public static Avaliacao avaliar(Contexto c) {
        int score = 0;
        List<String> motivos = new ArrayList<>();
        if (c.valor().compareTo(c.limiteRecusa()) >= 0) {
            score += 80;
            motivos.add("valor acima do limite da loja");
        } else if (c.valor().compareTo(c.limiteAnalise()) >= 0) {
            score += 40;
            motivos.add("valor alto");
        }
        if (c.email() != null && c.email().contains("@")
                && DOMINIOS_DESCARTAVEIS.contains(c.email().substring(c.email().indexOf('@') + 1).toLowerCase())) {
            score += 30;
            motivos.add("e-mail descartável");
        }
        if (c.recusasRecentes() >= 3) {
            score += 80;
            motivos.add("várias recusas seguidas neste pedido");
        } else if (c.recusasRecentes() == 2) {
            score += 20;
            motivos.add("duas recusas recentes");
        }
        if (c.parcelas() > 6 && c.valor().compareTo(c.limiteAnalise()) >= 0) {
            score += 10;
            motivos.add("parcelamento longo em compra grande");
        }
        if (c.cpf() != null && !c.cpf().isBlank() && !cpfValido(c.cpf())) {
            score += 20;
            motivos.add("CPF inválido");
        }
        Decisao d = score >= LIMITE_RECUSA ? Decisao.RECUSAR : score >= LIMITE_ANALISE ? Decisao.ANALISAR : Decisao.APROVAR;
        return new Avaliacao(score, d, motivos);
    }

    static boolean cpfValido(String cpf) {
        String d = cpf.replaceAll("\\D", "");
        if (d.length() != 11 || d.chars().distinct().count() == 1) {
            return false;
        }
        for (int t = 9; t < 11; t++) {
            int soma = 0;
            for (int i = 0; i < t; i++) {
                soma += (d.charAt(i) - '0') * (t + 1 - i);
            }
            int dv = (soma * 10) % 11 % 10;
            if (dv != d.charAt(t) - '0') {
                return false;
            }
        }
        return true;
    }
}
