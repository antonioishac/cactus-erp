-- Cobrança de um pedido num gateway de pagamento. O pedido continua sendo a fonte da verdade da situação
-- (AGUARDANDO_PAGAMENTO -> PAGO); esta tabela guarda a tentativa de pagamento e garante idempotência do webhook
-- pela chave (gateway, referencia_externa).
CREATE TABLE pagamento_pedido (
    id                  BIGINT        NOT NULL AUTO_INCREMENT,
    pedido_id           BIGINT        NOT NULL,
    gateway             VARCHAR(30)   NOT NULL COMMENT 'SIMULADOR | MERCADO_PAGO (futuro)',
    referencia_externa  VARCHAR(80)   NOT NULL COMMENT 'Id da cobrança no gateway',
    forma_pagamento     VARCHAR(20)   NOT NULL,
    valor               DECIMAL(18,2) NOT NULL,
    situacao            VARCHAR(15)   NOT NULL DEFAULT 'PENDENTE' COMMENT 'PENDENTE | APROVADO | RECUSADO',
    codigo_pagamento    VARCHAR(500)  NULL COMMENT 'PIX copia-e-cola, linha digitável ou similar devolvido pelo gateway',
    data_criacao        DATETIME(6)   NOT NULL,
    data_atualizacao    DATETIME(6)   NOT NULL,
    criado_por          VARCHAR(100)  NULL,
    atualizado_por      VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_pagamento_gateway_referencia (gateway, referencia_externa),
    KEY idx_pagamento_pedido (pedido_id),
    CONSTRAINT fk_pagamento_pedido FOREIGN KEY (pedido_id) REFERENCES pedido (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
