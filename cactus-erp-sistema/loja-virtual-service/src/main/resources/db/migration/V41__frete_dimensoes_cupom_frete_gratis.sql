-- E2: peso e dimensões para cotação de frete por itens (cubagem). Fallback: variante -> produto -> padrão da loja -> padrão global.
ALTER TABLE produto_loja
    ADD COLUMN peso_kg        DECIMAL(10,3) NULL COMMENT 'Peso unitário (kg) usado quando a variante não informa',
    ADD COLUMN comprimento_cm DECIMAL(7,1)  NULL,
    ADD COLUMN largura_cm     DECIMAL(7,1)  NULL,
    ADD COLUMN altura_cm      DECIMAL(7,1)  NULL;

ALTER TABLE variante_produto_loja
    ADD COLUMN comprimento_cm DECIMAL(7,1) NULL,
    ADD COLUMN largura_cm     DECIMAL(7,1) NULL,
    ADD COLUMN altura_cm      DECIMAL(7,1) NULL;

ALTER TABLE loja
    ADD COLUMN peso_padrao_kg        DECIMAL(10,3) NULL COMMENT 'Peso unitário assumido para item sem peso',
    ADD COLUMN comprimento_padrao_cm DECIMAL(7,1)  NULL,
    ADD COLUMN largura_padrao_cm     DECIMAL(7,1)  NULL,
    ADD COLUMN altura_padrao_cm      DECIMAL(7,1)  NULL;

-- Cupom de frete grátis (tipo FRETE_GRATIS, valor 0): tipo VARCHAR(12) já comporta o novo valor.
ALTER TABLE cupom_loja MODIFY COLUMN tipo VARCHAR(12) NOT NULL COMMENT 'PERCENTUAL | VALOR_FIXO | FRETE_GRATIS';
