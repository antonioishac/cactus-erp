-- Terminal do PDV = empresa + dispositivo + id do terminal (o id do terminal repete entre instalações).
-- Sustenta o filtro por dispositivo em "Vendas do PDV" e a listagem de terminais disponíveis.
ALTER TABLE venda_pdv
    ADD KEY idx_venda_pdv_terminal (empresa_id, pdv_dispositivo_id, pdv_caixa_id);
