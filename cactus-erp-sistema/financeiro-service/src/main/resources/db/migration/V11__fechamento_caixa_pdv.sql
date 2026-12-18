-- Fechamento de turno do PDV (FECHAMENTO_CAIXA): totais e conferência final, só consulta/auditoria.
CREATE TABLE fechamento_caixa_pdv (
    registro_id            BIGINT         NOT NULL,
    empresa_id             BIGINT         NOT NULL,
    conta_id               BIGINT         NOT NULL,
    data_abertura          DATE           NULL,
    data_fechamento        DATE           NOT NULL,
    total_venda            DECIMAL(18, 2) NOT NULL,
    total_sangria          DECIMAL(18, 2) NOT NULL,
    total_suprimento       DECIMAL(18, 2) NOT NULL,
    valor_fisico_conferido DECIMAL(18, 2) NOT NULL,
    valor_divergencia      DECIMAL(18, 2) NOT NULL,
    operador               VARCHAR(120)   NULL,
    PRIMARY KEY (registro_id),
    KEY idx_fechamento_pdv_conta_data (conta_id, data_fechamento),
    KEY idx_fechamento_pdv_empresa_data (empresa_id, data_fechamento)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
