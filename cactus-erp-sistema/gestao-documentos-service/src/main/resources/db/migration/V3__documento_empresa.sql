-- Separação por empresa. NULL: pasta compartilhada; documento legado, visível só a quem tem GED_GERENCIAR.
ALTER TABLE documento ADD COLUMN empresa_id BIGINT NULL, ADD KEY idx_documento_empresa (empresa_id, situacao, data_fim_vigencia);
ALTER TABLE pasta_documento ADD COLUMN empresa_id BIGINT NULL, ADD KEY idx_pasta_documento_empresa (empresa_id);
-- Único vínculo que identifica a empresa sem consultar outro serviço.
UPDATE documento SET empresa_id = entidade_id WHERE entidade_tipo = 'EMPRESA';
