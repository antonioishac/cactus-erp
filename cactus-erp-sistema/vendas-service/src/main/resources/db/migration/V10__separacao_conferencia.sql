ALTER TABLE venda_cabecalho
    ADD COLUMN separacao_concluida_em DATETIME(6) NULL,
    ADD COLUMN separacao_usuario VARCHAR(100) NULL,
    ADD INDEX idx_venda_separacao (empresa_id, situacao, separacao_concluida_em);

ALTER TABLE venda_item ADD COLUMN quantidade_conferida DECIMAL(18,6) NULL;
