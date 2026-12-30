-- Linhas antigas ficam sem empresa (somem para usuários) até o ETL reprocessar o mês.
ALTER TABLE compras_fornecedor_resumo
    ADD COLUMN empresa_id BIGINT NULL AFTER ano_mes,
    DROP INDEX uk_compras_fornecedor_resumo,
    ADD UNIQUE KEY uk_compras_fornecedor_resumo (ano_mes, empresa_id, fornecedor_id);
