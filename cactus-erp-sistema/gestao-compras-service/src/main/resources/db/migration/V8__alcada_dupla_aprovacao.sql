ALTER TABLE configuracao_compras_empresa
    ADD COLUMN limite_dupla_aprovacao DECIMAL(18,6) NULL;
ALTER TABLE pedido_compra
    ADD COLUMN primeiro_aprovador_id BIGINT NULL;
