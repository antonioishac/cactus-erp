-- MDF-e de carga própria (tpEmit=2): o manifesto agrupa NF-e autorizadas da própria empresa, sem CT-e.
ALTER TABLE mdfe_cabecalho
    ADD COLUMN tipo_emitente VARCHAR(1) NOT NULL DEFAULT '1' COMMENT 'tpEmit: 1=prestador de serviço (CT-e); 2=carga própria (NF-e)';

-- Cada documento vinculado é um CT-e OU uma NF-e.
ALTER TABLE mdfe_documento_vinculado
    MODIFY COLUMN cte_cabecalho_id BIGINT NULL,
    ADD COLUMN nota_fiscal_id BIGINT NULL,
    ADD KEY idx_mdfe_documento_nfe (nota_fiscal_id),
    ADD CONSTRAINT fk_mdfe_documento_nfe FOREIGN KEY (nota_fiscal_id) REFERENCES nota_fiscal_eletronica (id);
