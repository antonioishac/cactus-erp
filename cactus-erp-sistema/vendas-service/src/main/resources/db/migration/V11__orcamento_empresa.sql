-- Isolamento por empresa dos orçamentos. Os já convertidos herdam a empresa da venda; os demais ficam nulos (visíveis a todas).
ALTER TABLE venda_orcamento ADD COLUMN empresa_id BIGINT NULL, ADD KEY idx_venda_orcamento_empresa (empresa_id);

UPDATE venda_orcamento o
   SET o.empresa_id = (SELECT MIN(v.empresa_id) FROM venda_cabecalho v WHERE v.venda_orcamento_id = o.id);
