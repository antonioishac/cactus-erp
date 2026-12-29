-- Texto dos adicionais vindo do PDV e comissão por item (base do estorno na devolução parcial).
ALTER TABLE venda_pdv_item
    ADD COLUMN texto_opcoes VARCHAR(255) NULL,
    ADD COLUMN valor_comissao DECIMAL(18,6) NULL;
