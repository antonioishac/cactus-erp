-- Eventos de negócio recusados pelo motor (sem regra ativa, contas inválidas): guardados para reprocessar
-- depois de corrigida a regra. Os serviços de origem não reenviam, então sem isto o fato se perderia.
CREATE TABLE evento_contabil_pendente (
    id               BIGINT        NOT NULL AUTO_INCREMENT,
    empresa_id       BIGINT        NOT NULL,
    evento           VARCHAR(40)   NOT NULL,
    origem_id        BIGINT        NOT NULL,
    valor            DECIMAL(18,6) NOT NULL,
    data_lancamento  DATE          NOT NULL,
    numero_documento VARCHAR(30)   NULL,
    principal        DECIMAL(18,6) NULL,
    juros            DECIMAL(18,6) NULL,
    multa            DECIMAL(18,6) NULL,
    desconto         DECIMAL(18,6) NULL,
    motivo           VARCHAR(250)  NOT NULL,
    tentativas       INT           NOT NULL,
    cancelado        BIT(1)        NOT NULL COMMENT 'origem estornada/descartada antes de ser contabilizada',
    data_criacao     DATETIME(6)   NOT NULL,
    data_atualizacao DATETIME(6)   NOT NULL,
    criado_por       VARCHAR(100)  NULL,
    atualizado_por   VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_evento_pendente_origem (empresa_id, evento, origem_id),
    KEY idx_evento_pendente_lista (empresa_id, cancelado, data_lancamento)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
