-- Documento fiscal da venda online dentro da UF (NF-e 55 ou NFC-e 65) por empresa, loja e UF de destino.
-- Interestadual é sempre NF-e e não é configurável. loja_id 0 = todas as lojas; uf_destino '' = qualquer UF.
CREATE TABLE documento_venda_online (
    id                  BIGINT       NOT NULL AUTO_INCREMENT,
    empresa_id          BIGINT       NOT NULL,
    loja_id             BIGINT       NOT NULL DEFAULT 0,
    uf_destino          VARCHAR(2)   NOT NULL DEFAULT '',
    modelo              VARCHAR(4)   NOT NULL COMMENT 'NFE | NFCE',
    data_criacao        DATETIME(6)  NOT NULL,
    data_atualizacao    DATETIME(6)  NOT NULL,
    criado_por          VARCHAR(100) NULL,
    atualizado_por      VARCHAR(100) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_documento_venda_online (empresa_id, loja_id, uf_destino)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
