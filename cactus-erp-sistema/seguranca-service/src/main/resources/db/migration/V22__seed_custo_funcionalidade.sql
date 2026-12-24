-- Permissão própria para custo, margem e lucro em relatórios (REL-01); substitui o uso de PRODUCAO_CONSULTAR.
INSERT INTO funcionalidade (modulo_id, codigo, nome, situacao, data_criacao, data_atualizacao, criado_por, atualizado_por)
SELECT f.modulo_id, 'CUSTO_CONSULTAR', 'Ver custo, margem e lucro', 'A', NOW(6), NOW(6), 'seed', 'seed'
FROM funcionalidade f
WHERE f.codigo = 'BI_CONSULTAR' AND NOT EXISTS (SELECT 1 FROM funcionalidade WHERE codigo = 'CUSTO_CONSULTAR');

INSERT INTO papel_funcionalidade (papel_id, funcionalidade_id)
SELECT p.id, f.id FROM papel p JOIN funcionalidade f ON f.codigo = 'CUSTO_CONSULTAR'
WHERE p.nome IN ('ADMIN', 'GERENTE');
