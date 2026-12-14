ALTER TABLE pedido ADD COLUMN data_entrega DATETIME(6) NULL AFTER data_pagamento;

-- Devolução do pedido inteiro (uma por pedido). SOLICITADA -> APROVADA -> CONCLUIDA, ou RECUSADA.
CREATE TABLE devolucao (
    id                BIGINT        NOT NULL AUTO_INCREMENT,
    pedido_id         BIGINT        NOT NULL,
    loja_id           BIGINT        NOT NULL,
    situacao          VARCHAR(12)   NOT NULL COMMENT 'SOLICITADA | APROVADA | RECUSADA | CONCLUIDA',
    motivo            VARCHAR(250)  NOT NULL,
    resposta          VARCHAR(250)  NULL,
    valor_reembolsado DECIMAL(18,2) NULL COMMENT 'Reembolsado pelo gateway; 0 = acertar por fora',
    data_criacao      DATETIME(6)   NOT NULL,
    data_atualizacao  DATETIME(6)   NOT NULL,
    criado_por        VARCHAR(100)  NULL,
    atualizado_por    VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_devolucao_pedido (pedido_id),
    KEY idx_devolucao_loja_situacao (loja_id, situacao, id),
    CONSTRAINT fk_devolucao_pedido FOREIGN KEY (pedido_id) REFERENCES pedido (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
