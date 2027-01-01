package br.com.cactusdigital.erp.contabilidade.entity;

/** Evento de negócio contabilizável; cada um pertence a uma {@link OrigemLancamentoContabil}. */
public enum EventoContabil {
    VENDA_FATURADA(OrigemLancamentoContabil.VENDA),
    /** Venda fechada no PDV (origem = venda_pdv do vendas-service; numeração separada da venda do ERP). */
    PDV_VENDA_FATURADA(OrigemLancamentoContabil.VENDA),
    COMPRA_RECEBIDA(OrigemLancamentoContabil.COMPRA),
    /** Devolução a fornecedor sem NF-e (débito fornecedor, crédito estoque); origem = devolução do gestao-compras. */
    COMPRA_DEVOLVIDA(OrigemLancamentoContabil.COMPRA),
    CONTA_RECEBER_BAIXADA(OrigemLancamentoContabil.FINANCEIRO),
    CONTA_PAGAR_BAIXADA(OrigemLancamentoContabil.FINANCEIRO),
    /** Repasse de cartão/PIX recebido: principal = bruto, desconto = taxa de adquirência, valor = líquido recebido. */
    RECEBIVEL_CARTAO_BAIXADO(OrigemLancamentoContabil.FINANCEIRO),
    /** Material consumido na produção (débito produto em processo, crédito matéria-prima); origem = apontamento. */
    PRODUCAO_CONSUMO(OrigemLancamentoContabil.PRODUCAO),
    /** Mão de obra/máquina aplicada (débito produto em processo, crédito custos aplicados); origem = apontamento. */
    PRODUCAO_TRANSFORMACAO(OrigemLancamentoContabil.PRODUCAO),
    /** Entrada do acabado (débito produto acabado, crédito produto em processo); origem = apontamento. */
    PRODUCAO_ENTRADA(OrigemLancamentoContabil.PRODUCAO);

    private final OrigemLancamentoContabil origem;

    EventoContabil(OrigemLancamentoContabil origem) {
        this.origem = origem;
    }

    public OrigemLancamentoContabil origem() {
        return origem;
    }
}
