-- IBS/CBS na NF-e: diferimento (CST 510/515, grupo gDif — UB21/UB40/UB59) e tributação regular (grupo gTribRegular —
-- UB68-UB72d), NT 2025.002-RTC v1.61 / schema PL_010i. Tudo nulo quando o item não usa o grupo.
ALTER TABLE nota_fiscal_eletronica_item
    ADD COLUMN percentual_diferimento             DECIMAL(7,4)  NULL COMMENT 'pDif (%), igual em IBS-UF, IBS-Mun e CBS',
    ADD COLUMN valor_diferimento_ibs_uf           DECIMAL(15,2) NULL COMMENT 'gIBSUF/gDif/vDif = vBC x pAliqEfet x pDif (UB23-10)',
    ADD COLUMN valor_diferimento_ibs_municipio    DECIMAL(15,2) NULL COMMENT 'gIBSMun/gDif/vDif (UB42-10)',
    ADD COLUMN valor_diferimento_cbs              DECIMAL(15,2) NULL COMMENT 'gCBS/gDif/vDif (UB61-10)',
    ADD COLUMN cst_regular_ibs_cbs                CHAR(3)       NULL COMMENT 'gTribRegular/CSTReg',
    ADD COLUMN classificacao_regular_ibs_cbs      CHAR(6)       NULL COMMENT 'gTribRegular/cClassTribReg',
    ADD COLUMN aliquota_efetiva_reg_ibs_uf        DECIMAL(7,4)  NULL,
    ADD COLUMN valor_tributo_reg_ibs_uf           DECIMAL(15,2) NULL COMMENT 'vTribRegIBSUF = vBC x pAliqEfetRegIBSUF (UB72-10)',
    ADD COLUMN aliquota_efetiva_reg_ibs_municipio DECIMAL(7,4)  NULL,
    ADD COLUMN valor_tributo_reg_ibs_municipio    DECIMAL(15,2) NULL COMMENT 'UB72b-10',
    ADD COLUMN aliquota_efetiva_reg_cbs           DECIMAL(7,4)  NULL,
    ADD COLUMN valor_tributo_reg_cbs              DECIMAL(15,2) NULL COMMENT 'UB72d-10';

ALTER TABLE nota_fiscal_eletronica
    ADD COLUMN valor_diferimento_ibs_uf        DECIMAL(15,2) NULL COMMENT 'IBSCBSTot/gIBS/gIBSUF/vDif',
    ADD COLUMN valor_diferimento_ibs_municipio DECIMAL(15,2) NULL COMMENT 'IBSCBSTot/gIBS/gIBSMun/vDif',
    ADD COLUMN valor_diferimento_cbs           DECIMAL(15,2) NULL COMMENT 'IBSCBSTot/gCBS/vDif';
