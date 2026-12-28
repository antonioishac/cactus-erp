-- Contrato de manutenção preventiva: abre uma OS a cada intervalo.
CREATE TABLE os_contrato (
    id                BIGINT        NOT NULL AUTO_INCREMENT,
    empresa_id        BIGINT        NOT NULL,
    cliente_id        BIGINT        NOT NULL,
    colaborador_id    BIGINT        NULL,
    os_status_id      BIGINT        NOT NULL,
    descricao         VARCHAR(250)  NOT NULL,
    valor             DECIMAL(18,6) NOT NULL DEFAULT 0,
    intervalo_meses   INT           NOT NULL,
    proxima_data      DATE          NOT NULL,
    ativo             TINYINT(1)    NOT NULL DEFAULT 1,
    data_criacao      DATETIME(6)   NOT NULL,
    data_atualizacao  DATETIME(6)   NOT NULL,
    criado_por        VARCHAR(100)  NULL,
    atualizado_por    VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    KEY idx_os_contrato_vencimento (ativo, proxima_data),
    KEY idx_os_contrato_empresa (empresa_id),
    CONSTRAINT fk_os_contrato_status FOREIGN KEY (os_status_id) REFERENCES os_status (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
