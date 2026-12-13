-- Recebiveis de cartao/PIX das vendas do PDV (2026-12-13) + taxa de adquirencia por empresa x bandeira x modalidade.
-- Ver Javadoc de RecebivelCartaoPdvService.

-- bandeira 'TODAS' = taxa padrao da empresa para a modalidade (usada quando nao ha taxa especifica da bandeira).
-- prazo_dias NULL = prazo padrao (credito 30 x n, debito 1, PIX 0).
CREATE TABLE taxa_adquirencia (
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    empresa_id       BIGINT       NOT NULL,
    bandeira         VARCHAR(30)  NOT NULL DEFAULT 'TODAS',
    modalidade       VARCHAR(10)  NOT NULL COMMENT 'CREDITO | DEBITO | PIX',
    percentual_taxa  DECIMAL(8,4) NOT NULL DEFAULT 0,
    prazo_dias       INT          NULL,
    ativo            BOOLEAN      NOT NULL DEFAULT TRUE,
    data_criacao     DATETIME(6)  NOT NULL,
    data_atualizacao DATETIME(6)  NOT NULL,
    criado_por       VARCHAR(100) NULL,
    atualizado_por   VARCHAR(100) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_taxa_adquirencia (empresa_id, bandeira, modalidade)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- Um registro por parcela. Idempotencia: UNIQUE (dispositivo, tef_transacao_id, parcela). Sem TEF, tef_transacao_id
-- recebe a chave derivada 'R<registroDaVenda>-<ordem do pagamento>'.
CREATE TABLE recebivel_cartao (
    id                       BIGINT        NOT NULL AUTO_INCREMENT,
    empresa_id               BIGINT        NOT NULL,
    venda_registro_id        BIGINT        NOT NULL COMMENT 'RegistroSincronizacao.id da venda do PDV',
    pdv_dispositivo_id       VARCHAR(30)   NOT NULL,
    tef_transacao_id         VARCHAR(40)   NOT NULL,
    parcela                  INT           NOT NULL,
    total_parcelas           INT           NOT NULL,
    modalidade               VARCHAR(10)   NOT NULL,
    bandeira                 VARCHAR(30)   NULL,
    adquirente               VARCHAR(10)   NULL,
    nsu                      VARCHAR(30)   NULL,
    autorizacao              VARCHAR(20)   NULL,
    descricao                VARCHAR(150)  NULL,
    data_venda               DATE          NOT NULL,
    data_vencimento          DATE          NOT NULL,
    valor_bruto              DECIMAL(18,2) NOT NULL,
    percentual_taxa          DECIMAL(8,4)  NOT NULL,
    valor_taxa               DECIMAL(18,2) NOT NULL,
    valor_liquido            DECIMAL(18,2) NOT NULL,
    situacao                 VARCHAR(12)   NOT NULL COMMENT 'A_RECEBER | RECEBIDO | CANCELADO',
    data_recebimento         DATE          NULL,
    valor_recebido           DECIMAL(18,2) NULL,
    conta_bancaria_id        BIGINT        NULL,
    observacao_baixa         VARCHAR(250)  NULL,
    conciliado               BOOLEAN       NOT NULL DEFAULT FALSE,
    data_conciliacao         DATE          NULL,
    referencia_conciliacao   VARCHAR(100)  NULL,
    data_cancelamento        DATETIME(6)   NULL,
    registro_cancelamento_id BIGINT        NULL,
    data_criacao             DATETIME(6)   NOT NULL,
    data_atualizacao         DATETIME(6)   NOT NULL,
    criado_por               VARCHAR(100)  NULL,
    atualizado_por           VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_recebivel_cartao_tef (pdv_dispositivo_id, tef_transacao_id, parcela),
    KEY idx_recebivel_empresa_venc_sit (empresa_id, data_vencimento, situacao),
    KEY idx_recebivel_empresa_bandeira (empresa_id, bandeira, modalidade),
    KEY idx_recebivel_venda (empresa_id, venda_registro_id),
    KEY idx_recebivel_nsu (nsu)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
