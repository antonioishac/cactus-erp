-- Lojista (painel da loja virtual): usuário externo preso a UMA loja do loja-virtual-service (referência solta).
ALTER TABLE usuario ADD COLUMN loja_id BIGINT NULL COMMENT 'Preenchido = lojista: só enxerga a própria loja';
