-- Mensalidade do plano da loja (SaaS): uma por loja e competência (AAAA-MM). Sem gateway: a baixa é feita pela plataforma.
CREATE TABLE mensalidade_loja (
    id                BIGINT        NOT NULL AUTO_INCREMENT,
    loja_id           BIGINT        NOT NULL,
    competencia       CHAR(7)       NOT NULL COMMENT 'AAAA-MM',
    plano             VARCHAR(15)   NOT NULL COMMENT 'Plano vigente na geração',
    valor             DECIMAL(18,2) NOT NULL,
    vencimento        DATE          NOT NULL,
    situacao_cobranca VARCHAR(10)   NOT NULL DEFAULT 'ABERTA' COMMENT 'ABERTA | PAGA | CANCELADA',
    data_pagamento    DATE          NULL,
    data_criacao      DATETIME(6)   NOT NULL,
    data_atualizacao  DATETIME(6)   NOT NULL,
    criado_por        VARCHAR(100)  NULL,
    atualizado_por    VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_mensalidade_loja_competencia (loja_id, competencia),
    KEY ix_mensalidade_situacao_vencimento (situacao_cobranca, vencimento)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
