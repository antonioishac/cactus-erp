-- Cliente do ERP que recebe os títulos das vendas online da loja (o comprador não é cadastrado no ERP).
ALTER TABLE loja ADD COLUMN cliente_erp_id BIGINT NULL;

CREATE TABLE integracao_financeira (
    id               BIGINT        NOT NULL AUTO_INCREMENT,
    loja_id          BIGINT        NOT NULL,
    pedido_id        BIGINT        NOT NULL,
    tipo             VARCHAR(8)    NOT NULL COMMENT 'LANCAR | CANCELAR',
    empresa_id       BIGINT        NOT NULL,
    cliente_erp_id   BIGINT        NOT NULL,
    valor            DECIMAL(18,6) NOT NULL,
    data_emissao     DATE          NOT NULL,
    data_vencimento  DATE          NOT NULL,
    situacao         VARCHAR(10)   NOT NULL COMMENT 'PENDENTE | REJEITADO | ENVIADO',
    tentativas       INT           NOT NULL DEFAULT 0,
    ultimo_erro      VARCHAR(500)  NULL,
    data_criacao     DATETIME(6)   NOT NULL,
    data_atualizacao DATETIME(6)   NOT NULL,
    criado_por       VARCHAR(100)  NULL,
    atualizado_por   VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_integracao_financeira (pedido_id, tipo),
    KEY idx_financeira_situacao (situacao, id),
    KEY idx_financeira_loja (loja_id, situacao)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
