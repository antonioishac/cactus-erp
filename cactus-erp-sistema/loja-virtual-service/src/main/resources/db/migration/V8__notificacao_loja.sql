-- Outbox de notificações transacionais ao comprador. Gravada na mesma transação da mudança de situação do pedido;
-- um despachante assíncrono envia e marca ENVIADA (ou FALHA após esgotar as tentativas).
CREATE TABLE notificacao_loja (
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    pedido_id         BIGINT       NOT NULL,
    evento            VARCHAR(25)  NOT NULL COMMENT 'PEDIDO_CRIADO | PEDIDO_PAGO | PEDIDO_ENVIADO | PEDIDO_ENTREGUE | PEDIDO_CANCELADO',
    destinatario      VARCHAR(120) NOT NULL,
    assunto           VARCHAR(200) NOT NULL,
    corpo             TEXT         NOT NULL,
    situacao          VARCHAR(10)  NOT NULL DEFAULT 'PENDENTE' COMMENT 'PENDENTE | ENVIADA | FALHA',
    tentativas        INT          NOT NULL DEFAULT 0,
    ultimo_erro       VARCHAR(300) NULL,
    data_envio        DATETIME(6)  NULL,
    data_criacao      DATETIME(6)  NOT NULL,
    data_atualizacao  DATETIME(6)  NOT NULL,
    criado_por        VARCHAR(100) NULL,
    atualizado_por    VARCHAR(100) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_notificacao_pedido_evento (pedido_id, evento),
    KEY idx_notificacao_situacao (situacao, id),
    CONSTRAINT fk_notificacao_pedido FOREIGN KEY (pedido_id) REFERENCES pedido (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
