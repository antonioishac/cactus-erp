package br.com.cactuserp.pdv.service;

import br.com.cactuserp.pdv.entity.ContaAberta;
import br.com.cactuserp.pdv.entity.ContaAbertaItem;
import br.com.cactuserp.pdv.entity.ContaAbertaParte;
import br.com.cactuserp.pdv.entity.SituacaoItemConta;
import br.com.cactuserp.pdv.entity.StatusParteConta;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Monta as linhas da pré-conta (conferência para o cliente — não é documento fiscal) em 40 colunas. Texto puro: serve
 * à impressão térmica e à prévia em tela.
 */
public final class PreContaFormatter {

    public static final int COLUNAS = 40;
    private static final NumberFormat MOEDA = NumberFormat.getNumberInstance(Locale.forLanguageTag("pt-BR"));

    static {
        MOEDA.setMinimumFractionDigits(2);
        MOEDA.setMaximumFractionDigits(2);
    }

    private PreContaFormatter() {
    }

    public static List<String> linhas(ContaAberta conta, List<ContaAbertaParte> partes, String nomeLoja) {
        List<String> l = new ArrayList<>();
        if (nomeLoja != null && !nomeLoja.isBlank()) l.add(centro(nomeLoja));
        l.add(centro("*** PRE-CONTA - NAO E DOCUMENTO FISCAL ***"));
        l.add(conta.getMesa() != null ? "Mesa " + conta.getMesa().getNumero()
                : conta.getCodigoComanda() != null ? "Comanda " + conta.getCodigoComanda() : "Conta " + conta.getId());
        if (conta.getNumeroPessoas() != null) l.add("Pessoas: " + conta.getNumeroPessoas());
        l.add("-".repeat(COLUNAS));
        BigDecimal subtotal = BigDecimal.ZERO;
        for (ContaAbertaItem it : conta.getItens()) {
            if (it.getSituacao() != SituacaoItemConta.A) continue;
            String esq = qtd(it.getQuantidade()) + " x " + it.getDescricao();
            l.add(duas(esq, moeda(it.getValorTotal())));
            if (it.getObservacao() != null && !it.getObservacao().isBlank()) l.add("   (" + it.getObservacao() + ")");
            subtotal = subtotal.add(it.getValorTotal());
        }
        l.add("-".repeat(COLUNAS));
        l.add(duas("Subtotal", moeda(subtotal)));
        if (conta.cobraTaxaServico()) {
            l.add(duas("Taxa de servico " + conta.getTaxaServicoPercentual().stripTrailingZeros().toPlainString() + "%",
                    moeda(conta.getValorTaxaServico())));
        } else {
            l.add("Taxa de servico: nao cobrada");
        }
        l.add(duas("TOTAL", moeda(conta.getValorTotal())));
        if (partes != null && partes.stream().anyMatch(p -> p.getStatus() != StatusParteConta.X)) {
            l.add("-".repeat(COLUNAS));
            l.add("DIVISAO DA CONTA");
            for (ContaAbertaParte p : partes) {
                if (p.getStatus() == StatusParteConta.X) continue;
                l.add(duas(p.getNumero() + ". " + p.getRotulo(), moeda(p.getValorTotal())));
            }
        }
        return l;
    }

    static String moeda(BigDecimal v) {
        return "R$ " + MOEDA.format(v == null ? BigDecimal.ZERO : v.setScale(2, RoundingMode.HALF_UP));
    }

    private static String qtd(BigDecimal q) {
        BigDecimal s = q.stripTrailingZeros();
        return s.scale() <= 0 ? s.toBigInteger().toString() : s.toPlainString().replace('.', ',');
    }

    private static String duas(String esq, String dir) {
        int espaco = COLUNAS - dir.length() - 1;
        if (esq.length() > espaco) esq = esq.substring(0, Math.max(0, espaco));
        return esq + " ".repeat(Math.max(1, COLUNAS - esq.length() - dir.length())) + dir;
    }

    private static String centro(String t) {
        if (t.length() >= COLUNAS) return t.substring(0, COLUNAS);
        return " ".repeat((COLUNAS - t.length()) / 2) + t;
    }
}
