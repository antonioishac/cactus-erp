ALTER TABLE pedido_compra
    ADD COLUMN recebimento_iniciado_em DATETIME(6) NULL,
    ADD COLUMN recebimento_pendente_id BIGINT NULL;
