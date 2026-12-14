-- Cupom de desconto por loja. O desconto incide só sobre o subtotal (nunca sobre o frete).
CREATE TABLE cupom_loja (
    id                BIGINT        NOT NULL AUTO_INCREMENT,
    loja_id           BIGINT        NOT NULL,
    codigo            VARCHAR(30)   NOT NULL COMMENT 'Sempre em maiúsculas',
    tipo              VARCHAR(12)   NOT NULL COMMENT 'PERCENTUAL | VALOR_FIXO',
    valor             DECIMAL(18,2) NOT NULL COMMENT 'Percentual (0-100) ou valor em reais',
    valor_minimo      DECIMAL(18,2) NULL COMMENT 'Subtotal mínimo do pedido para o cupom valer',
    valido_ate        DATE          NULL,
    usos_maximos      INT           NULL COMMENT 'NULL = ilimitado',
    usos_realizados   INT           NOT NULL DEFAULT 0,
    situacao          CHAR(1)       NOT NULL DEFAULT 'A',
    data_criacao      DATETIME(6)   NOT NULL,
    data_atualizacao  DATETIME(6)   NOT NULL,
    criado_por        VARCHAR(100)  NULL,
    atualizado_por    VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_cupom_loja_codigo (loja_id, codigo)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

ALTER TABLE pedido
    ADD COLUMN valor_desconto DECIMAL(18,6) NULL,
    ADD COLUMN cupom_codigo   VARCHAR(30)   NULL;
