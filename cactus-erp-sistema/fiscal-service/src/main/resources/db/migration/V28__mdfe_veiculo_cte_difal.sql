ALTER TABLE mdfe_cabecalho
    ADD COLUMN tipo_rodado VARCHAR(2) NULL,
    ADD COLUMN tipo_carroceria VARCHAR(2) NULL;

-- DIFAL do CT-e (ICMSUFFim): informados na geração.
ALTER TABLE cte_cabecalho
    ADD COLUMN aliquota_interna_uf_fim DECIMAL(5,2) NULL,
    ADD COLUMN percentual_fcp_uf_fim DECIMAL(5,2) NULL;
