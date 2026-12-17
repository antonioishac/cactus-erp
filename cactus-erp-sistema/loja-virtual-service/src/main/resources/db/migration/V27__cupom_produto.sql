-- Cupom/promoção restrito a um produto (tem precedência sobre categoria_loja_id).
ALTER TABLE cupom_loja
    ADD COLUMN produto_loja_id BIGINT NULL COMMENT 'NULL = não restrito a produto';
