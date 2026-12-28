-- BI-04: custo do dia da venda congelado no cubo. valor_custeado = parte do valor que tem custo conhecido.
ALTER TABLE faturamento_dimensao_diario
    ADD COLUMN custo          DECIMAL(18,6) NULL,
    ADD COLUMN valor_custeado DECIMAL(18,6) NULL;
