-- APP-06: taxa por bairro, pedido mínimo e tempo estimado; APP-07: etapa de delivery do pedido.
CREATE TABLE loja_entrega (
    id                  BIGINT        NOT NULL AUTO_INCREMENT,
    loja_id             BIGINT        NOT NULL,
    pedido_minimo       DECIMAL(18,2) NULL,
    tempo_entrega_min   INT           NULL,
    tempo_retirada_min  INT           NULL,
    somente_bairro      BIT           NOT NULL,
    bairros_json        TEXT          NULL,
    data_criacao        DATETIME(6)   NOT NULL,
    data_atualizacao    DATETIME(6)   NOT NULL,
    criado_por          VARCHAR(100)  NULL,
    atualizado_por      VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_loja_entrega_loja (loja_id),
    CONSTRAINT fk_loja_entrega_loja FOREIGN KEY (loja_id) REFERENCES loja (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

ALTER TABLE pedido
    ADD COLUMN etapa VARCHAR(20) NULL,
    ADD COLUMN tempo_estimado_min INT NULL;
