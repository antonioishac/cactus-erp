-- ICMS com redução de base, ST, crédito do Simples e DIFAL (grupo ICMSUFDest). Tudo nulo quando o item não usa.
ALTER TABLE nota_fiscal_eletronica_item
    ADD COLUMN cest                     VARCHAR(7)    NULL,
    ADD COLUMN percentual_reducao_bc    DECIMAL(7,4)  NULL COMMENT 'pRedBC',
    ADD COLUMN mva                      DECIMAL(9,4)  NULL COMMENT 'pMVAST',
    ADD COLUMN percentual_reducao_bc_st DECIMAL(7,4)  NULL COMMENT 'pRedBCST',
    ADD COLUMN aliquota_st              DECIMAL(7,4)  NULL,
    ADD COLUMN valor_base_st            DECIMAL(15,2) NULL,
    ADD COLUMN valor_st                 DECIMAL(15,2) NULL,
    ADD COLUMN percentual_credito_sn    DECIMAL(7,4)  NULL,
    ADD COLUMN valor_credito_sn         DECIMAL(15,2) NULL,
    ADD COLUMN valor_base_uf_destino    DECIMAL(15,2) NULL COMMENT 'vBCUFDest',
    ADD COLUMN aliquota_uf_destino      DECIMAL(7,4)  NULL COMMENT 'pICMSUFDest',
    ADD COLUMN aliquota_interestadual   DECIMAL(7,4)  NULL COMMENT 'pICMSInter',
    ADD COLUMN valor_icms_uf_destino    DECIMAL(15,2) NULL,
    ADD COLUMN percentual_fcp_destino   DECIMAL(7,4)  NULL,
    ADD COLUMN valor_fcp_destino        DECIMAL(15,2) NULL;
