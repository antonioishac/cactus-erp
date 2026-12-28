-- BI-03: ver as filiais lado a lado. Vale por empresa: só entra no comparativo a filial em que o usuário tem a permissão.
INSERT INTO funcionalidade (modulo_id, codigo, nome, situacao, data_criacao, data_atualizacao, criado_por, atualizado_por)
SELECT f.modulo_id, 'BI_COMPARAR_FILIAIS', 'Comparar filiais no BI', 'A', NOW(6), NOW(6), 'seed', 'seed'
FROM funcionalidade f
WHERE f.codigo = 'BI_CONSULTAR' AND NOT EXISTS (SELECT 1 FROM funcionalidade WHERE codigo = 'BI_COMPARAR_FILIAIS');

INSERT INTO papel_funcionalidade (papel_id, funcionalidade_id)
SELECT p.id, f.id FROM papel p JOIN funcionalidade f ON f.codigo = 'BI_COMPARAR_FILIAIS'
WHERE p.nome IN ('ADMIN', 'GERENTE');
