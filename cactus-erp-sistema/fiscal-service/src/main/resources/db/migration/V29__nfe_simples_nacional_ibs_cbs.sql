-- NF-e do Simples Nacional (NT 2026.005): cAtivSN e gTribSN do item. Nulos quando o item não leva os campos.
ALTER TABLE nota_fiscal_eletronica_item
    ADD COLUMN codigo_atividade_sn VARCHAR(2)    NULL COMMENT 'cAtivSN (I17d)',
    ADD COLUMN aliquota_ibs_sn     DECIMAL(7,4)  NULL COMMENT 'gTribSN/gIBSSN/pIBSSN',
    ADD COLUMN valor_ibs_sn        DECIMAL(15,2) NULL COMMENT 'gTribSN/gIBSSN/vIBSSN',
    ADD COLUMN aliquota_cbs_sn     DECIMAL(7,4)  NULL COMMENT 'gTribSN/gCBSSN/pCBSSN',
    ADD COLUMN valor_cbs_sn        DECIMAL(15,2) NULL COMMENT 'gTribSN/gCBSSN/vCBSSN';
