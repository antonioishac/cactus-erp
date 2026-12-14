-- Itens de uma devolução parcial. Devolução sem linhas aqui é do pedido inteiro (como as anteriores).
CREATE TABLE devolucao_item (
    id                BIGINT        NOT NULL AUTO_INCREMENT,
    devolucao_id      BIGINT        NOT NULL,
    item_pedido_id    BIGINT        NOT NULL,
    quantidade        DECIMAL(18,6) NOT NULL,
    data_criacao      DATETIME(6)   NOT NULL,
    data_atualizacao  DATETIME(6)   NOT NULL,
    criado_por        VARCHAR(100)  NULL,
    atualizado_por    VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_devolucao_item (devolucao_id, item_pedido_id),
    CONSTRAINT fk_devolucao_item_devolucao FOREIGN KEY (devolucao_id) REFERENCES devolucao (id),
    CONSTRAINT fk_devolucao_item_pedido FOREIGN KEY (item_pedido_id) REFERENCES item_pedido (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- Acrescenta REDUZIR (o título passa a valer menos) aos tipos LANCAR e CANCELAR.
ALTER TABLE integracao_financeira MODIFY tipo VARCHAR(8) NOT NULL COMMENT 'LANCAR | CANCELAR | REDUZIR';
