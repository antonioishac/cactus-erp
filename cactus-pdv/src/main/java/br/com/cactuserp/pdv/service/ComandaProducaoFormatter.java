package br.com.cactuserp.pdv.service;

import br.com.cactuserp.pdv.entity.ContaAberta;
import br.com.cactuserp.pdv.entity.ContaAbertaItem;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/** Comanda de produção (cozinha/bar) de mesa, comanda ou delivery. Não é documento fiscal. */
public final class ComandaProducaoFormatter {

    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("dd/MM HH:mm");

    private ComandaProducaoFormatter() {
    }

    public static List<ContaAbertaItem> pendentes(ContaAberta conta) {
        return conta.getItens().stream()
                .filter(i -> i.aguardaProducao() || i.aguardaAvisoCancelamento())
                .toList();
    }

    public static List<String> linhas(ContaAberta conta, List<ContaAbertaItem> itens, LocalDateTime agora) {
        List<String> l = new ArrayList<>();
        l.add(conta.getMesa() != null ? "MESA " + conta.getMesa().getNumero()
                : conta.getCodigoComanda() != null ? "COMANDA " + conta.getCodigoComanda()
                : "CONTA " + conta.getId());
        l.add(HORA.format(agora));
        l.add("-".repeat(PreContaFormatter.COLUNAS));
        for (ContaAbertaItem i : itens) {
            String prefixo = i.aguardaAvisoCancelamento() ? "** CANCELADO ** " : "";
            l.add(prefixo + i.getQuantidade().stripTrailingZeros().toPlainString().replace('.', ',')
                    + " x " + i.getDescricao());
            if (i.getObservacao() != null && !i.getObservacao().isBlank()) {
                l.add("   OBS: " + i.getObservacao());
            }
        }
        return l;
    }
}
