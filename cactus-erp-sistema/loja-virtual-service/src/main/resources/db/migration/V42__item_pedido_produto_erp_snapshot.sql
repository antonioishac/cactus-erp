-- Snapshot do produto do ERP no item do pedido: o fiscal-service usa para buscar a tributacao
-- (ICMS/PIS/COFINS/IBS/CBS) da NFC-e de empresa do Regime Normal. NULL = item sem produto do ERP (modo standalone).
ALTER TABLE item_pedido ADD COLUMN produto_erp_id_snapshot BIGINT NULL AFTER variante_produto_loja_id;
