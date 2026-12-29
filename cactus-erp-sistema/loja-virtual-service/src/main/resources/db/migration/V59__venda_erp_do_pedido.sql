-- Pedido pago vira venda no ERP quando os quatro cadastros de vendas estão definidos na loja.
ALTER TABLE loja
    ADD COLUMN venda_vendedor_erp_id  BIGINT NULL,
    ADD COLUMN venda_condicao_erp_id  BIGINT NULL,
    ADD COLUMN venda_nota_tipo_erp_id BIGINT NULL,
    ADD COLUMN venda_forma_erp_id     BIGINT NULL;

ALTER TABLE integracao_financeira
    MODIFY tipo VARCHAR(16) NOT NULL COMMENT 'LANCAR | CANCELAR | REDUZIR | VENDA | CANCELAR_VENDA';
