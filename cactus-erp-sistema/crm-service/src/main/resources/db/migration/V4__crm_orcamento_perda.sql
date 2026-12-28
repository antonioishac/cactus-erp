ALTER TABLE oportunidade
    ADD COLUMN orcamento_id    BIGINT      NULL COMMENT 'FK solta pro VendaOrcamento do vendas-service',
    ADD COLUMN categoria_perda VARCHAR(20) NULL;

UPDATE oportunidade SET categoria_perda = 'OUTRO' WHERE situacao = 'PERDIDA';
