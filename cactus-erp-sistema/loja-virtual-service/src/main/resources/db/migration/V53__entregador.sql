-- APP-12 (fatia): entregadores por loja, atribuição do pedido, código de entrega e acerto.
CREATE TABLE entregador (
    id BIGINT NOT NULL AUTO_INCREMENT,
    loja_id BIGINT NOT NULL,
    nome VARCHAR(100) NOT NULL,
    telefone VARCHAR(20),
    ativo BOOLEAN NOT NULL DEFAULT TRUE,
    token_hash CHAR(64),
    token_expira_em DATETIME(6),
    data_criacao DATETIME(6) NOT NULL,
    data_atualizacao DATETIME(6) NOT NULL,
    criado_por VARCHAR(100),
    atualizado_por VARCHAR(100),
    PRIMARY KEY (id),
    UNIQUE KEY uk_entregador_token (token_hash),
    KEY idx_entregador_loja (loja_id),
    CONSTRAINT fk_entregador_loja FOREIGN KEY (loja_id) REFERENCES loja (id) ON DELETE CASCADE
);
ALTER TABLE pedido
    ADD COLUMN entregador_id BIGINT,
    ADD COLUMN codigo_entrega VARCHAR(4),
    ADD COLUMN tentativas_codigo INT NOT NULL DEFAULT 0,
    ADD COLUMN acerto_em DATETIME(6),
    ADD KEY idx_pedido_entregador (entregador_id, acerto_em, situacao),
    ADD CONSTRAINT fk_pedido_entregador FOREIGN KEY (entregador_id) REFERENCES entregador (id);
