-- PRD-11b: item da venda no PDV (loja:dispositivo:item), para a devolução usar a composição daquela venda.
ALTER TABLE montagem_baixa
    ADD COLUMN referencia VARCHAR(80) NULL,
    ADD KEY idx_montagem_baixa_referencia (referencia, produto_id);
