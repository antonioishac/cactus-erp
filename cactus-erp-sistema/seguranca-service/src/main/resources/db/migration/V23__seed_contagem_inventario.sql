-- Quem só conta não recebe saldo nem diferença na contagem cega. Nenhum papel ganha a permissão aqui:
-- quem gerencia o inventário já conta, e o administrador atribui a quem for só contador.
INSERT INTO funcionalidade (modulo_id, codigo, nome, situacao, data_criacao, data_atualizacao, criado_por, atualizado_por)
SELECT f.modulo_id, 'ESTOQUE_INVENTARIO_CONTAR', 'Apontar contagem de inventário', 'A', NOW(6), NOW(6), 'seed', 'seed'
FROM funcionalidade f
WHERE f.codigo = 'ESTOQUE_INVENTARIO_GERENCIAR'
  AND NOT EXISTS (SELECT 1 FROM funcionalidade WHERE codigo = 'ESTOQUE_INVENTARIO_CONTAR');
