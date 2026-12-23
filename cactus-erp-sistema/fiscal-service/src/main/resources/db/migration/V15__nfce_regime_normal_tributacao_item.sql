-- NFC-e da Loja no Regime Normal (CRT 3): tributacao por item (ICMS/PIS/COFINS) e IBS/CBS (Reforma Tributaria).
-- Todas as colunas sao NULL: nota de Simples Nacional continua usando so csosn.
ALTER TABLE nota_fiscal_consumidor_item
    ADD COLUMN produto_erp_id            BIGINT        NULL AFTER variante_produto_loja_id,
    ADD COLUMN cst_icms                  VARCHAR(3)    NULL AFTER csosn,
    ADD COLUMN aliquota_icms             DECIMAL(9,4)  NULL,
    ADD COLUMN valor_base_icms           DECIMAL(18,6) NULL,
    ADD COLUMN valor_icms                DECIMAL(18,6) NULL,
    ADD COLUMN cst_pis                   VARCHAR(2)    NULL,
    ADD COLUMN aliquota_pis              DECIMAL(9,4)  NULL,
    ADD COLUMN valor_pis                 DECIMAL(18,6) NULL,
    ADD COLUMN cst_cofins                VARCHAR(2)    NULL,
    ADD COLUMN aliquota_cofins           DECIMAL(9,4)  NULL,
    ADD COLUMN valor_cofins              DECIMAL(18,6) NULL,
    ADD COLUMN cst_ibs_cbs               VARCHAR(3)    NULL,
    ADD COLUMN classificacao_ibs_cbs     VARCHAR(6)    NULL,
    ADD COLUMN valor_base_ibs_cbs        DECIMAL(18,2) NULL,
    ADD COLUMN aliquota_ibs_uf           DECIMAL(9,4)  NULL,
    ADD COLUMN valor_ibs_uf              DECIMAL(18,2) NULL,
    ADD COLUMN aliquota_ibs_municipio    DECIMAL(9,4)  NULL,
    ADD COLUMN valor_ibs_municipio       DECIMAL(18,2) NULL,
    ADD COLUMN valor_ibs                 DECIMAL(18,2) NULL,
    ADD COLUMN aliquota_cbs              DECIMAL(9,4)  NULL,
    ADD COLUMN valor_cbs                 DECIMAL(18,2) NULL;
