-- Venda gerada por pedido pago da loja virtual (estoque e título já lançados pela loja).
ALTER TABLE venda_cabecalho
    ADD COLUMN pedido_loja_id BIGINT NULL,
    ADD UNIQUE KEY uk_venda_pedido_loja (pedido_loja_id);
