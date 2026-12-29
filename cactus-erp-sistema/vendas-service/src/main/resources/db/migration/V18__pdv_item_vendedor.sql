-- Vendedor do item da venda do PDV, quando difere do vendedor da venda.
ALTER TABLE venda_pdv_item ADD COLUMN vendedor_id BIGINT NULL;
