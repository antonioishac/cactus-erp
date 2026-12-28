-- COM-05: aprovar desconto de orçamento/venda acima da alçada do vendedor.
INSERT INTO funcionalidade (modulo_id, codigo, nome, situacao, data_criacao, data_atualizacao, criado_por, atualizado_por)
SELECT f.modulo_id, 'VENDAS_APROVAR_DESCONTO', 'Aprovar desconto acima da alçada do vendedor', 'A', NOW(6), NOW(6), 'seed', 'seed'
FROM funcionalidade f
WHERE f.codigo = 'VENDAS_GERENCIAR' AND NOT EXISTS (SELECT 1 FROM funcionalidade WHERE codigo = 'VENDAS_APROVAR_DESCONTO');

INSERT INTO papel_funcionalidade (papel_id, funcionalidade_id)
SELECT p.id, f.id FROM papel p JOIN funcionalidade f ON f.codigo = 'VENDAS_APROVAR_DESCONTO'
WHERE p.nome IN ('ADMIN', 'GERENTE');
