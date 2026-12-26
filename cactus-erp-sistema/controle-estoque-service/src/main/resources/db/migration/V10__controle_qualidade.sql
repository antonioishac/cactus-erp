-- PRD-17: plano de inspeção por produto e inspeção das entradas em quarentena (bloqueio_estoque).
CREATE TABLE plano_inspecao (
    id                   BIGINT        NOT NULL AUTO_INCREMENT,
    empresa_id           BIGINT        NOT NULL,
    produto_id           BIGINT        NOT NULL,
    instrucoes           VARCHAR(1000) NOT NULL,
    inspecionar_producao BOOLEAN       NOT NULL,
    inspecionar_compra   BOOLEAN       NOT NULL,
    ativo                BOOLEAN       NOT NULL,
    data_criacao         DATETIME(6)   NOT NULL,
    data_atualizacao     DATETIME(6)   NOT NULL,
    criado_por           VARCHAR(100)  NULL,
    atualizado_por       VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_plano_inspecao (empresa_id, produto_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE inspecao_qualidade (
    id               BIGINT        NOT NULL AUTO_INCREMENT,
    empresa_id       BIGINT        NOT NULL,
    produto_id       BIGINT        NOT NULL,
    deposito_id      BIGINT        NOT NULL,
    bloqueio_id      BIGINT        NOT NULL,
    origem_tipo      VARCHAR(25)   NOT NULL,
    origem_id        BIGINT        NULL,
    quantidade       DECIMAL(18,6) NOT NULL,
    situacao         VARCHAR(10)   NOT NULL,
    parecer          VARCHAR(500)  NULL,
    usuario_id       BIGINT        NULL,
    data_decisao     DATETIME(6)   NULL,
    data_criacao     DATETIME(6)   NOT NULL,
    data_atualizacao DATETIME(6)   NOT NULL,
    criado_por       VARCHAR(100)  NULL,
    atualizado_por   VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    KEY idx_inspecao_empresa (empresa_id, situacao),
    KEY idx_inspecao_origem (origem_tipo, origem_id),
    UNIQUE KEY uk_inspecao_bloqueio (bloqueio_id),
    CONSTRAINT fk_inspecao_bloqueio FOREIGN KEY (bloqueio_id) REFERENCES bloqueio_estoque (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
