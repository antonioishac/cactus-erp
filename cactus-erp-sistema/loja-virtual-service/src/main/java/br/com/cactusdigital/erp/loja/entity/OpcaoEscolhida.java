package br.com.cactusdigital.erp.loja.entity;

import java.math.BigDecimal;
import java.util.List;
import java.util.stream.Collectors;

/** Fotografia da opção no momento em que o item entrou no carrinho. */
public record OpcaoEscolhida(Long opcaoId, String grupo, String nome, BigDecimal preco) {

    /** " (Borda: Catupiry; Adicionais: Bacon)" ou vazio. */
    public static String descrever(List<OpcaoEscolhida> opcoes) {
        if (opcoes == null || opcoes.isEmpty()) {
            return "";
        }
        return opcoes.stream().map(o -> o.grupo() + ": " + o.nome()).collect(Collectors.joining("; ", " (", ")"));
    }
}
