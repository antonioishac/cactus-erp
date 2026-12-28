-- CRM por empresa. Sem backfill: nada no schema cactus_crm indica a empresa dos registros antigos;
-- eles ficam com empresa_id nulo, visíveis só para quem tem CRM_GERENCIAR.
ALTER TABLE crm_lead     ADD COLUMN empresa_id BIGINT NULL, ADD KEY idx_lead_empresa (empresa_id, situacao);
ALTER TABLE oportunidade ADD COLUMN empresa_id BIGINT NULL, ADD KEY idx_oportunidade_empresa (empresa_id, situacao);
ALTER TABLE atividade    ADD COLUMN empresa_id BIGINT NULL, ADD KEY idx_atividade_empresa (empresa_id, data_hora);
ALTER TABLE interacao    ADD COLUMN empresa_id BIGINT NULL, ADD KEY idx_interacao_empresa (empresa_id);
