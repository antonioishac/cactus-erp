-- NF-e de devolução (finNFe=4): aponta a NF-e de origem e a chave referenciada. A devolução carrega o venda_id da
-- origem mas não ocupa a vaga de "NF-e ativa da venda" (uk_nota_fiscal_venda_ativa).
ALTER TABLE nota_fiscal_eletronica
    ADD COLUMN nota_origem_id     BIGINT      NULL,
    ADD COLUMN chave_referenciada VARCHAR(44) NULL,
    ADD KEY idx_nota_fiscal_origem (nota_origem_id),
    DROP INDEX uk_nota_fiscal_venda_ativa,
    DROP COLUMN venda_ativa_id;

ALTER TABLE nota_fiscal_eletronica
    ADD COLUMN venda_ativa_id BIGINT
        GENERATED ALWAYS AS (IF(situacao IN ('CANCELADA', 'REJEITADA') OR nota_origem_id IS NOT NULL, NULL, venda_id)) STORED,
    ADD UNIQUE KEY uk_nota_fiscal_venda_ativa (venda_ativa_id);
