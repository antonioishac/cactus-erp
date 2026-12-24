-- EST-05: reservas rastreáveis. saldo_estoque.quantidade_reservada = soma do pendente das reservas ATIVA.
CREATE TABLE reserva_estoque (
    id                   BIGINT        NOT NULL AUTO_INCREMENT,
    origem_tipo          VARCHAR(25)   NOT NULL,
    origem_id            BIGINT        NOT NULL,
    produto_id           BIGINT        NOT NULL,
    deposito_id          BIGINT        NOT NULL,
    quantidade           DECIMAL(18,6) NOT NULL,
    quantidade_consumida DECIMAL(18,6) NOT NULL DEFAULT 0,
    situacao             VARCHAR(15)   NOT NULL,
    expira_em            DATETIME(6)   NULL,
    data_criacao         DATETIME(6)   NOT NULL,
    data_atualizacao     DATETIME(6)   NOT NULL,
    criado_por           VARCHAR(100)  NULL,
    atualizado_por       VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_reserva_origem (origem_tipo, origem_id, produto_id, deposito_id),
    KEY idx_reserva_produto_deposito (produto_id, deposito_id, situacao),
    KEY idx_reserva_expiracao (situacao, expira_em),
    CONSTRAINT fk_reserva_deposito FOREIGN KEY (deposito_id) REFERENCES deposito (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
