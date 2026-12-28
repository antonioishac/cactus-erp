-- APP-04: complementos por produto; APP-05: horário de funcionamento da loja.
CREATE TABLE grupo_opcao (
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    produto_loja_id   BIGINT       NOT NULL,
    nome              VARCHAR(80)  NOT NULL,
    min_escolhas      INT          NOT NULL,
    max_escolhas      INT          NOT NULL,
    regra_preco       VARCHAR(10)  NOT NULL,
    ordem             INT          NOT NULL,
    data_criacao      DATETIME(6)  NOT NULL,
    data_atualizacao  DATETIME(6)  NOT NULL,
    criado_por        VARCHAR(100) NULL,
    atualizado_por    VARCHAR(100) NULL,
    PRIMARY KEY (id),
    KEY idx_grupo_opcao_produto (produto_loja_id),
    CONSTRAINT fk_grupo_opcao_produto FOREIGN KEY (produto_loja_id) REFERENCES produto_loja (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE opcao_produto (
    id                BIGINT        NOT NULL AUTO_INCREMENT,
    grupo_opcao_id    BIGINT        NOT NULL,
    nome              VARCHAR(80)   NOT NULL,
    preco             DECIMAL(18,6) NOT NULL,
    ativa             BOOLEAN       NOT NULL,
    ordem             INT           NOT NULL,
    data_criacao      DATETIME(6)  NOT NULL,
    data_atualizacao  DATETIME(6)  NOT NULL,
    criado_por        VARCHAR(100) NULL,
    atualizado_por    VARCHAR(100) NULL,
    PRIMARY KEY (id),
    KEY idx_opcao_produto_grupo (grupo_opcao_id),
    CONSTRAINT fk_opcao_produto_grupo FOREIGN KEY (grupo_opcao_id) REFERENCES grupo_opcao (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

ALTER TABLE item_carrinho ADD COLUMN opcoes_json TEXT NULL, ADD COLUMN observacao VARCHAR(200) NULL;
ALTER TABLE item_pedido ADD COLUMN opcoes_json TEXT NULL, ADD COLUMN observacao VARCHAR(200) NULL;

CREATE TABLE funcionamento_loja (
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    loja_id           BIGINT       NOT NULL,
    fechada_agora     BOOLEAN      NOT NULL,
    turnos_json       TEXT         NULL,
    data_criacao      DATETIME(6)  NOT NULL,
    data_atualizacao  DATETIME(6)  NOT NULL,
    criado_por        VARCHAR(100) NULL,
    atualizado_por    VARCHAR(100) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_funcionamento_loja (loja_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
