package br.com.cactusdigital.erp.financeiro.entity;

/** {@code VENDA} — gerada automaticamente por {@code vendas-service} ao confirmar uma venda (1 por parcela).
 * {@code PEDIDO_LOJA}/{@code MANUAL} registrados pra uso futuro/direto ({@code MANUAL} cobre avulso e
 * parcelado via {@code gerarParcelado}). {@code RENEGOCIACAO} (2026-09-06) — ver {@code OrigemContaPagar}. */
public enum OrigemContaReceber {
    VENDA,
    PEDIDO_LOJA,
    MANUAL,
    RENEGOCIACAO,
    /** Compra a prazo no fiado do PDV ({@code CLIENTE_FIADO_LANCAMENTO} tipo C) — {@code origemId} =
     * {@code RegistroSincronizacao.id} no sincronizacao-service. */
    FIADO_PDV,
    /** ICMS-ST cobrado pela NF-e além do valor da venda; {@code origemId} = venda. */
    VENDA_ST,
    /** Encerramento de ordem de serviço; {@code origemId} = OS. */
    ORDEM_SERVICO
}
