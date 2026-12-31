-- Chamadas remotas fora da transação: marcas de processamento em andamento.
ALTER TABLE importacao_nfe ADD COLUMN processando_desde DATETIME(6) NULL;
ALTER TABLE devolucao_compra
    ADD COLUMN concluida BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN iniciada_em DATETIME(6) NULL;
