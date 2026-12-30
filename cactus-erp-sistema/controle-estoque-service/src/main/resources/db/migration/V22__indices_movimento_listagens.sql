-- Ficha do produto e listagens por depósito (período/ordem por data) e curva ABC (saídas do período).
CREATE INDEX idx_movimento_produto_data ON estoque_movimento (produto_id, data_movimento);
CREATE INDEX idx_movimento_deposito_data ON estoque_movimento (deposito_id, data_movimento);
CREATE INDEX idx_movimento_tipo_data ON estoque_movimento (tipo_movimento, data_movimento);
