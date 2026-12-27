-- Endereços do filtro do inventário cíclico, para avisar na contagem onde mais o produto está.
ALTER TABLE inventario_fisico ADD COLUMN endereco_ids TEXT NULL;
