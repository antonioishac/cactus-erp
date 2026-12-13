package br.com.cactuserp.pdv.entity;

import java.util.EnumSet;
import java.util.Set;

/**
 * Situação da transação TEF ({@code PDV_TEF_TRANSACAO.SITUACAO}). Máquina de estados:
 * <pre>
 * INICIADA   -> APROVADA | NEGADA | INCERTA
 * INCERTA    -> DESFEITA | NEGADA          (resolvida consultando/desfazendo no host)
 * APROVADA   -> CONFIRMADA (CNF) | DESFEITA (NCN)
 * CONFIRMADA -> CANCELADA (CNC)
 * </pre>
 * Pendentes ({@link #pendente()}) são as que exigem ação: INICIADA/INCERTA (resultado desconhecido) e APROVADA
 * (valor capturado sem CNF/NCN) — nunca podem ficar assim depois que a venda terminar.
 */
public enum StatusTef {
    INICIADA("I"), APROVADA("A"), NEGADA("N"), INCERTA("U"), CONFIRMADA("C"), DESFEITA("D"), CANCELADA("X");

    private final String codigo;

    StatusTef(String codigo) {
        this.codigo = codigo;
    }

    public String codigo() {
        return codigo;
    }

    public static StatusTef deCodigo(String codigo) {
        for (StatusTef s : values()) {
            if (s.codigo.equals(codigo)) {
                return s;
            }
        }
        throw new IllegalArgumentException("Situação TEF desconhecida: " + codigo);
    }

    public Set<StatusTef> destinos() {
        return switch (this) {
            case INICIADA -> EnumSet.of(APROVADA, NEGADA, INCERTA);
            case INCERTA -> EnumSet.of(DESFEITA, NEGADA);
            case APROVADA -> EnumSet.of(CONFIRMADA, DESFEITA);
            case CONFIRMADA -> EnumSet.of(CANCELADA);
            default -> EnumSet.noneOf(StatusTef.class);
        };
    }

    public boolean podeIrPara(StatusTef novo) {
        return destinos().contains(novo);
    }

    public boolean pendente() {
        return this == INICIADA || this == INCERTA || this == APROVADA;
    }
}
