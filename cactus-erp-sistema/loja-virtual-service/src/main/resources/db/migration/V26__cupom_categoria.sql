-- Cupom/promoção restrito a uma categoria: o desconto e o valor mínimo valem só sobre os itens dela.
ALTER TABLE cupom_loja
    ADD COLUMN categoria_loja_id BIGINT NULL COMMENT 'NULL = vale para o pedido todo';
