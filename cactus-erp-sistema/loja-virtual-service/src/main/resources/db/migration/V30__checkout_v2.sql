-- Checkout v2: PIX (BR Code com expiração), cartão tokenizado com parcelamento e antifraude, boleto, webhooks registrados
-- (reprocessáveis) e configuração de pagamento por loja.
ALTER TABLE pagamento_pedido
    ADD COLUMN expira_em           DATETIME(6)   NULL COMMENT 'PIX/boleto: depois disso o pagamento vira EXPIRADO',
    ADD COLUMN chave_idempotencia  VARCHAR(80)   NULL COMMENT 'Idempotency-Key do cliente; única por pedido',
    ADD COLUMN parcelas            INT           NOT NULL DEFAULT 1,
    ADD COLUMN valor_juros         DECIMAL(18,2) NOT NULL DEFAULT 0 COMMENT 'Juros do parcelamento embutidos em valor',
    ADD COLUMN valor_reembolsado   DECIMAL(18,2) NOT NULL DEFAULT 0,
    ADD COLUMN cartao_bandeira     VARCHAR(20)   NULL,
    ADD COLUMN cartao_final        VARCHAR(4)    NULL,
    ADD COLUMN score_antifraude    INT           NULL,
    ADD COLUMN motivos_antifraude  VARCHAR(300)  NULL,
    ADD COLUMN motivo_recusa       VARCHAR(200)  NULL,
    ADD COLUMN data_aprovacao      DATETIME(6)   NULL,
    ADD UNIQUE KEY uk_pagamento_idempotencia (pedido_id, chave_idempotencia),
    ADD KEY idx_pagamento_expiracao (situacao, expira_em);

-- Token de cartão (simulado): nunca guarda número completo nem CVV.
CREATE TABLE cartao_token (
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    token             VARCHAR(60)  NOT NULL,
    bandeira          VARCHAR(20)  NOT NULL,
    bin               VARCHAR(6)   NOT NULL,
    final_cartao      VARCHAR(4)   NOT NULL,
    validade_mes      INT          NOT NULL,
    validade_ano      INT          NOT NULL,
    titular           VARCHAR(80)  NOT NULL,
    expira_em         DATETIME(6)  NOT NULL,
    data_criacao      DATETIME(6)  NOT NULL,
    data_atualizacao  DATETIME(6)  NOT NULL,
    criado_por        VARCHAR(100) NULL,
    atualizado_por    VARCHAR(100) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_cartao_token (token)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- Todo webhook recebido fica registrado (inclusive o rejeitado) para auditoria e reprocessamento.
CREATE TABLE webhook_pagamento (
    id                  BIGINT       NOT NULL AUTO_INCREMENT,
    gateway             VARCHAR(30)  NOT NULL,
    referencia_externa  VARCHAR(80)  NULL,
    corpo               TEXT         NOT NULL,
    assinatura_valida   BOOLEAN      NOT NULL,
    situacao            VARCHAR(12)  NOT NULL COMMENT 'REJEITADO | RECEBIDO | PROCESSADO | IGNORADO | ERRO',
    erro                VARCHAR(300) NULL,
    tentativas          INT          NOT NULL DEFAULT 0,
    data_processamento  DATETIME(6)  NULL,
    data_criacao        DATETIME(6)  NOT NULL,
    data_atualizacao    DATETIME(6)  NOT NULL,
    criado_por          VARCHAR(100) NULL,
    atualizado_por      VARCHAR(100) NULL,
    PRIMARY KEY (id),
    KEY idx_webhook_situacao (situacao, id),
    KEY idx_webhook_referencia (gateway, referencia_externa)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- Regras de pagamento por loja (uma linha por loja; sem linha vale o padrão do código).
CREATE TABLE loja_config_pagamento (
    id                      BIGINT        NOT NULL AUTO_INCREMENT,
    loja_id                 BIGINT        NOT NULL,
    parcelas_max            INT           NOT NULL DEFAULT 12,
    parcelas_sem_juros      INT           NOT NULL DEFAULT 3,
    juros_mensal_percent    DECIMAL(6,3)  NOT NULL DEFAULT 1.990,
    parcela_minima          DECIMAL(10,2) NOT NULL DEFAULT 5.00,
    pix_expiracao_minutos   INT           NOT NULL DEFAULT 30,
    boleto_vencimento_dias  INT           NOT NULL DEFAULT 3,
    antifraude_valor_analise DECIMAL(12,2) NOT NULL DEFAULT 3000.00,
    antifraude_valor_recusa  DECIMAL(12,2) NOT NULL DEFAULT 15000.00,
    data_criacao            DATETIME(6)   NOT NULL,
    data_atualizacao        DATETIME(6)   NOT NULL,
    criado_por              VARCHAR(100)  NULL,
    atualizado_por          VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_config_pagamento_loja (loja_id),
    CONSTRAINT fk_config_pagamento_loja FOREIGN KEY (loja_id) REFERENCES loja (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
