-- Troca: a devolução pode pedir outra variante do mesmo produto no lugar do dinheiro (forma_reembolso = TROCA).
ALTER TABLE devolucao_item ADD COLUMN variante_troca_id BIGINT NULL;
ALTER TABLE devolucao ADD COLUMN codigo_rastreio_troca VARCHAR(60) NULL;

-- Moderação prévia opcional das avaliações: fica oculta e aguardando até a loja publicar.
ALTER TABLE loja_configuracao ADD COLUMN avaliacao_exige_aprovacao BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE avaliacao_produto ADD COLUMN aguardando_aprovacao BOOLEAN NOT NULL DEFAULT FALSE;
