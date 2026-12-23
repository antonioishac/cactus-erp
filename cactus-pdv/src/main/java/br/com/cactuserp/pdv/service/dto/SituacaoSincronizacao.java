package br.com.cactuserp.pdv.service.dto;

/** Situação resumida da sincronização com o ERP para o indicador visível nas telas. */
public record SituacaoSincronizacao(Estado estado, String texto) {

    public enum Estado { DESLIGADA, OK, ERRO, SINCRONIZANDO }
}
