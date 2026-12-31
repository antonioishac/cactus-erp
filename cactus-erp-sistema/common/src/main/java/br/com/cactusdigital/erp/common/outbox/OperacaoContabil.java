package br.com.cactusdigital.erp.common.outbox;

/** O que pedir ao contabilidade-service; cada operação tem o seu endpoint. */
public enum OperacaoContabil {

    CONTABILIZAR("/api/v1/contabilizacao/eventos"),
    ESTORNAR("/api/v1/contabilizacao/eventos/estorno"),
    AJUSTAR("/api/v1/contabilizacao/eventos/ajuste");

    private final String caminho;

    OperacaoContabil(String caminho) {
        this.caminho = caminho;
    }

    public String caminho() {
        return caminho;
    }
}
