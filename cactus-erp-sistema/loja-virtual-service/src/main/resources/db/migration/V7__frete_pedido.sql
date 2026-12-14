-- Serviço de frete escolhido no checkout e prazo prometido (valor_frete já existia em V3).
ALTER TABLE pedido
    ADD COLUMN servico_frete     VARCHAR(30) NULL COMMENT 'Código do serviço (ECONOMICO, EXPRESSO, RETIRADA_NA_LOJA...)',
    ADD COLUMN prazo_frete_dias  INT         NULL;
