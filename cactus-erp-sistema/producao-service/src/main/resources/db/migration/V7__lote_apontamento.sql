ALTER TABLE apontamento
    ADD COLUMN lote_codigo VARCHAR(60) NULL,
    ADD COLUMN lote_validade DATE NULL,
    ADD COLUMN lote_id BIGINT NULL;

ALTER TABLE apontamento_consumo
    ADD COLUMN lotes VARCHAR(500) NULL;
