-- Vitrine v2: filtros por categoria/marca, ordenações (mais vendidos, melhor avaliados, lançamentos, preço, desconto)
-- e autocomplete. Todos cobrem as subconsultas correlacionadas por produto da busca.
ALTER TABLE produto_loja
    ADD KEY idx_produto_vitrine_categoria (loja_id, situacao, categoria_loja_id),
    ADD KEY idx_produto_vitrine_marca (loja_id, situacao, marca),
    ADD KEY idx_produto_vitrine_novidade (loja_id, situacao, data_criacao);

ALTER TABLE variante_produto_loja
    ADD KEY idx_variante_vitrine_preco (produto_loja_id, situacao, preco_venda, preco_promocional);

ALTER TABLE avaliacao_produto
    ADD KEY idx_avaliacao_nota (produto_loja_id, oculta, nota);

ALTER TABLE item_pedido
    ADD KEY idx_item_pedido_variante (variante_produto_loja_id, pedido_id);

ALTER TABLE pedido
    ADD KEY idx_pedido_loja_situacao (loja_id, situacao);

ALTER TABLE categoria_loja
    ADD KEY idx_categoria_vitrine (loja_id, situacao, nome);
