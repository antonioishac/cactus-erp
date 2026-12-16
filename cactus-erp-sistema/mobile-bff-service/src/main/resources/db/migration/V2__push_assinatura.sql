-- Assinaturas de Web Push: um endpoint por aparelho/navegador; o mesmo endpoint nunca fica duas vezes.
CREATE TABLE push_assinatura (
    id               BIGINT        NOT NULL AUTO_INCREMENT,
    empresa_id       BIGINT        NOT NULL,
    usuario_id       BIGINT        NOT NULL,
    endpoint_hash    CHAR(64)      NOT NULL,
    endpoint         VARCHAR(1000) NOT NULL,
    chave_p256dh     VARCHAR(200)  NOT NULL,
    segredo_auth     VARCHAR(100)  NOT NULL,
    data_criacao     DATETIME(6)   NOT NULL,
    data_atualizacao DATETIME(6)   NOT NULL,
    criado_por       VARCHAR(100)  NULL,
    atualizado_por   VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_push_endpoint (endpoint_hash),
    KEY idx_push_empresa (empresa_id)
) ENGINE = InnoDB;
