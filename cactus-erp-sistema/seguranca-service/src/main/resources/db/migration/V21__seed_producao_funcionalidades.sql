-- Produção/PCP (producao-service): módulo, funcionalidades e grants no mesmo arquivo.
INSERT INTO modulo (codigo, nome, situacao, data_criacao, data_atualizacao, criado_por, atualizado_por)
SELECT 'PRODUCAO', 'Produção e Custos', 'A', NOW(6), NOW(6), 'seed', 'seed'
WHERE NOT EXISTS (SELECT 1 FROM modulo WHERE codigo = 'PRODUCAO');

INSERT INTO funcionalidade (modulo_id, codigo, nome, situacao, data_criacao, data_atualizacao, criado_por, atualizado_por)
SELECT m.id, f.codigo, f.nome, 'A', NOW(6), NOW(6), 'seed', 'seed'
FROM modulo m
JOIN (
  SELECT 'PRODUCAO_CONSULTAR' AS codigo, 'Consultar fichas técnicas, custos e preços de fabricação' AS nome UNION ALL
  SELECT 'PRODUCAO_GERENCIAR',           'Cadastrar fichas técnicas e perfis de preço'
) f ON TRUE
WHERE m.codigo = 'PRODUCAO';

INSERT INTO papel_funcionalidade (papel_id, funcionalidade_id)
SELECT p.id, f.id FROM papel p JOIN funcionalidade f ON f.codigo IN ('PRODUCAO_CONSULTAR', 'PRODUCAO_GERENCIAR')
WHERE p.nome IN ('ADMIN', 'GERENTE');

INSERT INTO papel_funcionalidade (papel_id, funcionalidade_id)
SELECT p.id, f.id FROM papel p JOIN funcionalidade f ON f.codigo = 'PRODUCAO_CONSULTAR'
WHERE p.nome IN ('SUPERVISOR', 'OPERADOR');
