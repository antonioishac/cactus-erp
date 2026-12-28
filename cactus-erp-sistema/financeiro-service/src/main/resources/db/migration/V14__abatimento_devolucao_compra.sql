ALTER TABLE baixa_conta_pagar
    ADD COLUMN devolucao_compra_id BIGINT NULL COMMENT 'Abatimento por devolução a fornecedor (gestao-compras-service)',
    ADD KEY idx_baixa_pagar_devolucao (devolucao_compra_id);
