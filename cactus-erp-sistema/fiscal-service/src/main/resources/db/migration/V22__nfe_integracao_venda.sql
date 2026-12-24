-- Reflexo da NF-e AUTORIZADA/CANCELADA em estoque e financeiro (devolução e ICMS-ST); nulo = pendente.
ALTER TABLE nota_fiscal_eletronica
    ADD COLUMN integrado_em    TIMESTAMP(6) NULL,
    ADD COLUMN integracao_erro VARCHAR(500) NULL;
