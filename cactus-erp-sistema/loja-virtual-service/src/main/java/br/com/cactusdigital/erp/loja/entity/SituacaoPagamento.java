package br.com.cactusdigital.erp.loja.entity;

import java.util.EnumSet;
import java.util.Set;

/**
 * Máquina de estados do pagamento. {@code PENDENTE} (aguardando o comprador/banco) vira {@code APROVADO},
 * {@code RECUSADO}, {@code EXPIRADO} (PIX/boleto vencidos), {@code CANCELADO} ou {@code EM_ANALISE} (antifraude).
 * Um PIX pago depois de expirar ainda é aceito (o dinheiro entrou) — por isso {@code EXPIRADO → APROVADO}.
 * {@code APROVADO} só sai por reembolso; {@code RECUSADO}, {@code CANCELADO} e {@code REEMBOLSADO} são finais.
 */
public enum SituacaoPagamento {
    PENDENTE,
    EM_ANALISE,
    APROVADO,
    RECUSADO,
    EXPIRADO,
    CANCELADO,
    REEMBOLSADO;

    public Set<SituacaoPagamento> destinos() {
        return switch (this) {
            case PENDENTE -> EnumSet.of(APROVADO, RECUSADO, EXPIRADO, CANCELADO, EM_ANALISE);
            case EM_ANALISE -> EnumSet.of(APROVADO, RECUSADO, CANCELADO);
            case EXPIRADO -> EnumSet.of(APROVADO);
            case APROVADO -> EnumSet.of(REEMBOLSADO);
            case RECUSADO, CANCELADO, REEMBOLSADO -> EnumSet.noneOf(SituacaoPagamento.class);
        };
    }

    public boolean podeIrPara(SituacaoPagamento destino) {
        return destinos().contains(destino);
    }

    /** O comprador ainda pode pagar (ou o antifraude ainda decide): bloqueia criar outra cobrança igual. */
    public boolean emAberto() {
        return this == PENDENTE || this == EM_ANALISE;
    }
}
