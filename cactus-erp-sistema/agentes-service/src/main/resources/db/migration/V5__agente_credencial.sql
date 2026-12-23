-- BYOK: chave de IA em nuvem trazida pela empresa. A chave fica CIFRADA (AES-GCM, chave mestra fora do banco);
-- só os 4 últimos caracteres ficam em claro, para exibir mascarado. Uma credencial por empresa.
CREATE TABLE agente_credencial (
    id                 BIGINT        NOT NULL AUTO_INCREMENT,
    empresa_id         BIGINT        NOT NULL,
    provedor           VARCHAR(30)   NOT NULL,
    url_base           VARCHAR(300)  NULL,
    modelo             VARCHAR(100)  NOT NULL,
    chave_cifrada      VARCHAR(1500) NOT NULL,
    chave_ultimos4     VARCHAR(4)    NOT NULL,
    ativa              BOOLEAN       NOT NULL DEFAULT TRUE,
    mes_referencia     CHAR(7)       NULL,
    tokens_entrada_mes BIGINT        NOT NULL DEFAULT 0,
    tokens_saida_mes   BIGINT        NOT NULL DEFAULT 0,
    ultimo_teste_em    DATETIME(6)   NULL,
    ultimo_teste_ok    BOOLEAN       NULL,
    data_criacao       DATETIME(6)   NOT NULL,
    data_atualizacao   DATETIME(6)   NOT NULL,
    criado_por         VARCHAR(100)  NULL,
    atualizado_por     VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_agente_credencial_empresa (empresa_id)
) ENGINE = InnoDB;
