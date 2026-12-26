-- Empresa da requisição. Antigas ficam NULL (sinalizadas na tela), salvo quando os pedidos
-- já gerados a partir delas apontam uma única empresa.
ALTER TABLE requisicao_compra ADD COLUMN empresa_id BIGINT NULL;
CREATE INDEX idx_requisicao_compra_empresa ON requisicao_compra (empresa_id);

UPDATE requisicao_compra r
JOIN (SELECT requisicao_id, MIN(empresa_id) AS empresa_id
      FROM (SELECT p.origem_id AS requisicao_id, p.empresa_id
            FROM pedido_compra p WHERE p.origem_tipo = 'REQUISICAO'
            UNION ALL
            SELECT c.requisicao_id, p.empresa_id
            FROM pedido_compra p JOIN cotacao_compra c ON c.id = p.origem_id
            WHERE p.origem_tipo = 'COTACAO') origens
      GROUP BY requisicao_id
      HAVING COUNT(DISTINCT empresa_id) = 1) o ON o.requisicao_id = r.id
SET r.empresa_id = o.empresa_id;
