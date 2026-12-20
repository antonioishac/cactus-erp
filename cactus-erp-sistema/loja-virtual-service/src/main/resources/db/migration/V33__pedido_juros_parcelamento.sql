-- Juros do parcelamento no cartão passam a compor o valor_total do pedido; valor_juros guarda a parcela embutida
-- para que o total sem juros (base do parcelamento) seja sempre recuperável: base = valor_total - valor_juros.
ALTER TABLE pedido
    ADD COLUMN valor_juros DECIMAL(18,6) NOT NULL DEFAULT 0 COMMENT 'Juros do parcelamento embutidos em valor_total';
