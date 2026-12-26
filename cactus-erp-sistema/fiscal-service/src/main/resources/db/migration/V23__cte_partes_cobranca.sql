-- CT-e: expedidor, recebedor, tomador "outros" (toma4) e cobranca (fatura/duplicatas). Partes sao clientes do cadastro.
ALTER TABLE cte_cabecalho
    ADD COLUMN expedidor_cliente_id  BIGINT        NULL,
    ADD COLUMN recebedor_cliente_id  BIGINT        NULL,
    ADD COLUMN tomador_cliente_id    BIGINT        NULL,
    ADD COLUMN fatura_numero         VARCHAR(60)   NULL,
    ADD COLUMN fatura_valor_original DECIMAL(18,2) NULL,
    ADD COLUMN fatura_valor_desconto DECIMAL(18,2) NULL;

CREATE TABLE cte_duplicata (
    id                  BIGINT        NOT NULL AUTO_INCREMENT,
    cte_cabecalho_id    BIGINT        NOT NULL,
    numero              VARCHAR(60)   NOT NULL,
    data_vencimento     DATE          NOT NULL,
    valor               DECIMAL(18,2) NOT NULL,
    data_criacao        DATETIME(6)   NOT NULL,
    data_atualizacao    DATETIME(6)   NOT NULL,
    criado_por          VARCHAR(100)  NULL,
    atualizado_por      VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    KEY idx_cte_duplicata_cabecalho (cte_cabecalho_id),
    CONSTRAINT fk_cte_duplicata_cabecalho FOREIGN KEY (cte_cabecalho_id) REFERENCES cte_cabecalho (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
