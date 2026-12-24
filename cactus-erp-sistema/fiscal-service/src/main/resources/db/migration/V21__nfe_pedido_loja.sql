-- NF-e de pedido da loja virtual (venda interestadual): sem venda/cliente do ERP; frete por item.
ALTER TABLE nota_fiscal_eletronica
    MODIFY COLUMN venda_id   BIGINT NULL,
    MODIFY COLUMN cliente_id BIGINT NULL,
    ADD COLUMN pedido_id           BIGINT NULL,
    ADD COLUMN codigo_ibge_destino INT    NULL;

ALTER TABLE nota_fiscal_eletronica
    ADD COLUMN pedido_ativo_id BIGINT
        GENERATED ALWAYS AS (IF(situacao IN ('CANCELADA', 'REJEITADA') OR nota_origem_id IS NOT NULL, NULL, pedido_id)) STORED,
    ADD UNIQUE KEY uk_nota_fiscal_pedido_ativo (pedido_ativo_id);

ALTER TABLE nota_fiscal_eletronica_item
    ADD COLUMN valor_frete DECIMAL(15,2) NULL;
