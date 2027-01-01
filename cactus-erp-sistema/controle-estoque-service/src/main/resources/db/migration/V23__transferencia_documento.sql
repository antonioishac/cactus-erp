-- Transferência com vários itens: as linhas do mesmo documento guardam o id da primeira.
ALTER TABLE transferencia_estoque
    ADD COLUMN documento_id BIGINT NULL,
    ADD KEY idx_transferencia_documento (documento_id);
