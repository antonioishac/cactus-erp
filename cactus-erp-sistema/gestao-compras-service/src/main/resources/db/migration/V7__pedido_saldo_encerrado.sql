ALTER TABLE pedido_compra
    ADD COLUMN saldo_encerrado_em DATETIME(6) NULL,
    ADD COLUMN saldo_encerrado_motivo VARCHAR(255) NULL;
