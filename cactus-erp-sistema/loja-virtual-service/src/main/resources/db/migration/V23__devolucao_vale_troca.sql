-- Devolução pode virar vale-troca (cupom de valor fixo, uso único) em vez de dinheiro de volta.
ALTER TABLE devolucao
    ADD COLUMN forma_reembolso VARCHAR(12) NOT NULL DEFAULT 'DINHEIRO' COMMENT 'DINHEIRO | VALE_TROCA' AFTER valor_reembolsado,
    ADD COLUMN codigo_vale     VARCHAR(30) NULL COMMENT 'código do cupom gerado quando forma_reembolso = VALE_TROCA' AFTER forma_reembolso;
