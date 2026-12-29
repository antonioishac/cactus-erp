-- Orçamento reservado por um cupom do PDV e vendedor/comissão da venda de balcão.
ALTER TABLE venda_orcamento ADD COLUMN pdv_referencia VARCHAR(100) NULL;
ALTER TABLE venda_pdv
    ADD COLUMN vendedor_id BIGINT NULL,
    ADD COLUMN valor_comissao DECIMAL(18,6) NULL;
