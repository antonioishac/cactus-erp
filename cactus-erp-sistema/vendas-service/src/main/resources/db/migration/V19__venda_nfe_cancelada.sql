-- Aviso do fiscal-service: última NF-e cancelada da venda (nulo = nenhuma pendente).
ALTER TABLE venda_cabecalho
    ADD COLUMN nfe_cancelada_numero BIGINT       NULL,
    ADD COLUMN nfe_cancelada_em     TIMESTAMP(6) NULL;
