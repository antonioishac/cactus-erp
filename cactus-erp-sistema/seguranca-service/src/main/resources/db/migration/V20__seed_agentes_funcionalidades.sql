-- Agentes de IA (agentes-service) — módulo novo, mesmo padrão de V13 (CRM): insere modulo + funcionalidades + grants
-- explícitos no mesmo arquivo.
--   AGENTES_CONSULTAR: ver a Central de Agentes (propostas, execuções, custo)
--   AGENTES_DECIDIR:   aprovar/rejeitar/desfazer propostas (muda dado do ERP, por isso separado de consultar)
--   AGENTES_GERENCIAR: ligar/desligar a IA da empresa, escolher política/modelo e disparar execução manual

INSERT INTO modulo (codigo, nome, situacao, data_criacao, data_atualizacao, criado_por, atualizado_por)
VALUES ('AGENTES', 'Agentes de IA', 'A', NOW(6), NOW(6), 'seed', 'seed');

INSERT INTO funcionalidade (modulo_id, codigo, nome, situacao, data_criacao, data_atualizacao, criado_por, atualizado_por)
SELECT m.id, f.codigo, f.nome, 'A', NOW(6), NOW(6), 'seed', 'seed'
FROM modulo m
JOIN (
  SELECT 'AGENTES_CONSULTAR' AS codigo, 'Consultar a Central de Agentes: propostas, execuções e custo' AS nome UNION ALL
  SELECT 'AGENTES_DECIDIR',             'Aprovar, rejeitar e desfazer propostas dos agentes' UNION ALL
  SELECT 'AGENTES_GERENCIAR',           'Ligar/desligar a IA da empresa, configurar agentes e disparar execução manual'
) f ON TRUE
WHERE m.codigo = 'AGENTES';

INSERT INTO papel_funcionalidade (papel_id, funcionalidade_id)
SELECT p.id, f.id FROM papel p JOIN funcionalidade f ON f.codigo LIKE 'AGENTES_%'
WHERE p.nome IN ('ADMIN', 'GERENTE');

-- SUPERVISOR só acompanha (a decisão muda cadastro/preço e fica com gerência).
INSERT INTO papel_funcionalidade (papel_id, funcionalidade_id)
SELECT p.id, f.id FROM papel p JOIN funcionalidade f ON f.codigo = 'AGENTES_CONSULTAR'
WHERE p.nome = 'SUPERVISOR';
