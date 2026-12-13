-- Contabilização automática (sub-fase 2 da Fase 14): regra evento de negócio -> débito/crédito.
-- Uma regra por (empresa, evento): 2 partidas de mesmo valor (conta débito / conta crédito).
CREATE TABLE regra_contabilizacao (
    id                      BIGINT       NOT NULL AUTO_INCREMENT,
    empresa_id              BIGINT       NOT NULL,
    evento                  VARCHAR(40)  NOT NULL COMMENT 'VENDA_FATURADA | COMPRA_RECEBIDA | CONTA_RECEBER_BAIXADA | CONTA_PAGAR_BAIXADA',
    descricao               VARCHAR(150) NULL,
    conta_debito_id         BIGINT       NOT NULL,
    conta_credito_id        BIGINT       NOT NULL,
    centro_custo_id         BIGINT       NULL,
    historico_modelo        VARCHAR(250) NOT NULL COMMENT 'placeholders: {evento}, {origemId}, {documento}',
    situacao                CHAR(1)      NOT NULL DEFAULT 'A',
    data_criacao            DATETIME(6)  NOT NULL,
    data_atualizacao        DATETIME(6)  NOT NULL,
    criado_por              VARCHAR(100) NULL,
    atualizado_por          VARCHAR(100) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_regra_contab_empresa_evento (empresa_id, evento),
    KEY idx_regra_contab_debito (conta_debito_id),
    KEY idx_regra_contab_credito (conta_credito_id),
    CONSTRAINT fk_regra_contab_debito FOREIGN KEY (conta_debito_id) REFERENCES plano_conta (id),
    CONSTRAINT fk_regra_contab_credito FOREIGN KEY (conta_credito_id) REFERENCES plano_conta (id),
    CONSTRAINT fk_regra_contab_centro_custo FOREIGN KEY (centro_custo_id) REFERENCES centro_custo (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- Idempotência por origem: um evento + origem_id gera no máximo UM lançamento por empresa.
-- Estornos não copiam evento_contabil (ficam NULL), então não colidem; NULLs não violam UNIQUE no MySQL.
ALTER TABLE lancamento_contabil
    ADD COLUMN evento_contabil VARCHAR(40) NULL AFTER origem_id,
    ADD UNIQUE KEY uk_lancamento_evento_origem (empresa_id, evento_contabil, origem_id);
