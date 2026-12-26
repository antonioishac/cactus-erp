-- REL-02: visões salvas e favoritos da central de relatórios.
CREATE TABLE visao_relatorio (
    id               BIGINT        NOT NULL AUTO_INCREMENT,
    empresa_id       BIGINT        NOT NULL,
    usuario_id       BIGINT        NOT NULL,
    modelo           VARCHAR(40)   NOT NULL,
    nome             VARCHAR(80)   NOT NULL,
    compartilhada    BIT(1)        NOT NULL,
    favorita         BIT(1)        NOT NULL,
    configuracao     VARCHAR(4000) NOT NULL,
    data_criacao     DATETIME(6)   NOT NULL,
    data_atualizacao DATETIME(6)   NOT NULL,
    criado_por       VARCHAR(100)  NULL,
    atualizado_por   VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    KEY idx_visao_empresa_usuario (empresa_id, usuario_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
