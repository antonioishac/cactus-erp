-- PRD-17: lote da quarentena, amostragem e checklist de inspeção.
ALTER TABLE bloqueio_estoque ADD COLUMN lote_id BIGINT NULL;
ALTER TABLE plano_inspecao
    ADD COLUMN amostra_percentual DECIMAL(5,2) NULL,
    ADD COLUMN exigir_checklist BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE inspecao_qualidade
    ADD COLUMN checklist VARCHAR(1000) NULL,
    ADD COLUMN quantidade_amostra DECIMAL(18,6) NULL,
    ADD COLUMN resultado_checklist VARCHAR(4000) NULL;
