ALTER TABLE pedido_compra
    ADD COLUMN email_enviado_em   DATETIME(6)  NULL,
    ADD COLUMN email_enviado_para VARCHAR(150) NULL;

ALTER TABLE devolucao_compra
    ADD COLUMN estornada_em       DATETIME(6)  NULL,
    ADD COLUMN motivo_estorno     VARCHAR(250) NULL,
    ADD COLUMN estorno_usuario_id BIGINT       NULL;
