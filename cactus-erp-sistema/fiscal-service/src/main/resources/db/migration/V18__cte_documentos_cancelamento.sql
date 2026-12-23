-- CT-e: documentos transportados (infDoc, obrigatório no CT-e normal) e evento de cancelamento (110111).
-- Ver Javadoc de CteDocumentoTransportado e CteCabecalhoService#cancelar.

CREATE TABLE cte_documento_transportado (
    id                  BIGINT        NOT NULL AUTO_INCREMENT,
    cte_cabecalho_id    BIGINT        NOT NULL,
    tipo                VARCHAR(10)   NOT NULL COMMENT 'NFE | OUTROS',
    chave_nfe           VARCHAR(44)   NULL COMMENT 'Só tipo NFE',
    tipo_documento      VARCHAR(2)    NULL COMMENT 'Só tipo OUTROS: 00 declaração, 10 dutoviário, 59 CF-e SAT, 65 NFC-e, 99 outros',
    descricao           VARCHAR(100)  NULL COMMENT 'Obrigatória quando tipo_documento = 99',
    numero              VARCHAR(20)   NULL,
    valor               DECIMAL(18,2) NULL,
    data_emissao        DATE          NULL,
    data_criacao        DATETIME(6)   NOT NULL,
    data_atualizacao    DATETIME(6)   NOT NULL,
    criado_por          VARCHAR(100)  NULL,
    atualizado_por      VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    KEY idx_cte_doc_transp_cabecalho (cte_cabecalho_id),
    CONSTRAINT fk_cte_doc_transp_cabecalho FOREIGN KEY (cte_cabecalho_id) REFERENCES cte_cabecalho (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

ALTER TABLE cte_cabecalho
    ADD COLUMN data_cancelamento          DATETIME(6)  NULL AFTER mensagem_sefaz,
    ADD COLUMN justificativa_cancelamento VARCHAR(255) NULL AFTER data_cancelamento,
    ADD COLUMN protocolo_cancelamento     VARCHAR(30)  NULL AFTER justificativa_cancelamento;
