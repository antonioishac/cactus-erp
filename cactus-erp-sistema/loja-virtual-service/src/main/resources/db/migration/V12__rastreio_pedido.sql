-- Rastreio: código informado pelo lojista ao marcar o pedido como ENVIADO.
ALTER TABLE pedido ADD COLUMN transportadora VARCHAR(60) NULL, ADD COLUMN codigo_rastreio VARCHAR(40) NULL;
