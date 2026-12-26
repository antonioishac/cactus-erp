ALTER TABLE transferencia_estoque
    ADD COLUMN usuario_aprovacao_id  BIGINT        NULL,
    ADD COLUMN data_aprovacao        DATETIME(6)   NULL,
    ADD COLUMN usuario_separacao_id  BIGINT        NULL,
    ADD COLUMN data_separacao        DATETIME(6)   NULL,
    ADD COLUMN quantidade_recebida   DECIMAL(18,6) NULL,
    ADD COLUMN motivo_divergencia    VARCHAR(250)  NULL;

-- Concluídas antes desta versão foram recebidas integralmente.
UPDATE transferencia_estoque SET quantidade_recebida = quantidade WHERE situacao = 'CONCLUIDA';
