-- Regras com várias partidas e rateio. Retrocompatível: regra SEM linhas aqui continua usando o par
-- conta_debito_id/conta_credito_id (agora opcional). Regra COM linhas usa só as partidas.
-- base_valor: componente do evento sobre o qual incide o percentual (TOTAL = principal+juros+multa-desconto).
-- percentual: rateio dentro do grupo (tipo_partida, base_valor); cada grupo soma 100 (validado no service).
ALTER TABLE regra_contabilizacao
    MODIFY COLUMN conta_debito_id  BIGINT NULL,
    MODIFY COLUMN conta_credito_id BIGINT NULL;

CREATE TABLE regra_contabilizacao_partida (
    id                      BIGINT        NOT NULL AUTO_INCREMENT,
    regra_contabilizacao_id BIGINT        NOT NULL,
    ordem                   INT           NOT NULL DEFAULT 0,
    tipo_partida            VARCHAR(10)   NOT NULL COMMENT 'DEBITO | CREDITO',
    conta_id                BIGINT        NOT NULL,
    centro_custo_id         BIGINT        NULL,
    base_valor              VARCHAR(15)   NOT NULL DEFAULT 'TOTAL' COMMENT 'TOTAL | PRINCIPAL | JUROS | MULTA | DESCONTO',
    percentual              DECIMAL(9,6)  NOT NULL DEFAULT 100,
    data_criacao            DATETIME(6)   NOT NULL,
    data_atualizacao        DATETIME(6)   NOT NULL,
    criado_por              VARCHAR(100)  NULL,
    atualizado_por          VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    KEY idx_regra_partida_regra (regra_contabilizacao_id, ordem),
    KEY idx_regra_partida_conta (conta_id),
    KEY idx_regra_partida_centro_custo (centro_custo_id),
    CONSTRAINT fk_regra_partida_regra FOREIGN KEY (regra_contabilizacao_id) REFERENCES regra_contabilizacao (id) ON DELETE CASCADE,
    CONSTRAINT fk_regra_partida_conta FOREIGN KEY (conta_id) REFERENCES plano_conta (id),
    CONSTRAINT fk_regra_partida_centro_custo FOREIGN KEY (centro_custo_id) REFERENCES centro_custo (id),
    CONSTRAINT ck_regra_partida_percentual CHECK (percentual > 0 AND percentual <= 100)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
