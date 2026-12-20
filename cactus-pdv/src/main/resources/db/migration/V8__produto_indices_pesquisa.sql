-- Performance da tela de pesquisa de produto (F11) e da leitura de código no caixa.
-- Antes: PRODUTO só tinha índice nas FKs e na PK; busca por GTIN/código de balança (a cada leitura no caixa) e por
-- nome (LIKE '%x%') varria a tabela inteira. Cada índice só é criado se ainda não existir (idempotente).

SET @ddl = (SELECT IF(COUNT(*) = 0, 'CREATE INDEX IDX_PRODUTO_GTIN ON PRODUTO (GTIN)', 'SELECT 1')
            FROM information_schema.statistics
            WHERE table_schema = DATABASE() AND table_name = 'PRODUTO' AND index_name = 'IDX_PRODUTO_GTIN');
PREPARE st FROM @ddl;
EXECUTE st;
DEALLOCATE PREPARE st;

SET @ddl = (SELECT IF(COUNT(*) = 0, 'CREATE INDEX IDX_PRODUTO_CODIGO_BALANCA ON PRODUTO (CODIGO_BALANCA)', 'SELECT 1')
            FROM information_schema.statistics
            WHERE table_schema = DATABASE() AND table_name = 'PRODUTO' AND index_name = 'IDX_PRODUTO_CODIGO_BALANCA');
PREPARE st FROM @ddl;
EXECUTE st;
DEALLOCATE PREPARE st;

SET @ddl = (SELECT IF(COUNT(*) = 0, 'CREATE INDEX IDX_PRODUTO_CODIGO_INTERNO ON PRODUTO (CODIGO_INTERNO)', 'SELECT 1')
            FROM information_schema.statistics
            WHERE table_schema = DATABASE() AND table_name = 'PRODUTO' AND index_name = 'IDX_PRODUTO_CODIGO_INTERNO');
PREPARE st FROM @ddl;
EXECUTE st;
DEALLOCATE PREPARE st;

SET @ddl = (SELECT IF(COUNT(*) = 0, 'CREATE FULLTEXT INDEX FT_PRODUTO_BUSCA ON PRODUTO (NOME, DESCRICAO, DESCRICAO_PDV)', 'SELECT 1')
            FROM information_schema.statistics
            WHERE table_schema = DATABASE() AND table_name = 'PRODUTO' AND index_name = 'FT_PRODUTO_BUSCA');
PREPARE st FROM @ddl;
EXECUTE st;
DEALLOCATE PREPARE st;
