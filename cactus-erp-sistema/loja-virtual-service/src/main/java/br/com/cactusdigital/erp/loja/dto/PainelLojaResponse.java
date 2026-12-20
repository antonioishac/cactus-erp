package br.com.cactusdigital.erp.loja.dto;

import java.math.BigDecimal;

/** Visão operacional do lojista: o que pede ação agora e como o período anda frente ao anterior. */
public record PainelLojaResponse(
        long aguardandoPagamento,
        long aSeparar,
        long emSeparacao,
        long aCaminho,
        long devolucoesSolicitadas,
        long avaliacoesSemResposta,
        long variantesEstoqueBaixo,
        long variantesSemEstoque,
        long produtosSemImagem,
        /** Faturamento do período anterior de mesmo tamanho; base da variação. */
        BigDecimal faturamentoAnterior,
        long pedidosAnterior) {
}
