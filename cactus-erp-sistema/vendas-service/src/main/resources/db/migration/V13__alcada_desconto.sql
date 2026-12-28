-- COM-05: alçada de desconto por vendedor (nulo = sem limite) e registro de quem aprovou o desconto acima dela.
ALTER TABLE vendedor ADD COLUMN alcada_desconto DECIMAL(18,6) NULL;
ALTER TABLE venda_orcamento ADD COLUMN desconto_aprovado DECIMAL(18,6) NULL, ADD COLUMN desconto_aprovado_por VARCHAR(100) NULL;
ALTER TABLE venda_cabecalho ADD COLUMN desconto_aprovado DECIMAL(18,6) NULL, ADD COLUMN desconto_aprovado_por VARCHAR(100) NULL;
CREATE INDEX idx_venda_orcamento_situacao_validade ON venda_orcamento (situacao, validade);
