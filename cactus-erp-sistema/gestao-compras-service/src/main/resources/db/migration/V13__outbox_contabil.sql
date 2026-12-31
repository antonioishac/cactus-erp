-- Outbox dos pedidos à contabilidade: gravada na transação do fato e entregue com retentativa (common.outbox).
CREATE TABLE outbox_contabil (
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    operacao          VARCHAR(12)  NOT NULL,
    empresa_id        BIGINT       NOT NULL,
    evento            VARCHAR(60)  NOT NULL,
    origem_id         BIGINT       NOT NULL,
    corpo             TEXT         NOT NULL,
    situacao          VARCHAR(10)  NOT NULL,
    tentativas        INT          NOT NULL,
    proxima_tentativa DATETIME(6)  NOT NULL,
    ultimo_erro       VARCHAR(500) NULL,
    criado_em         DATETIME(6)  NOT NULL,
    enviado_em        DATETIME(6)  NULL,
    PRIMARY KEY (id),
    KEY idx_outbox_contabil_fila (situacao, proxima_tentativa),
    KEY idx_outbox_contabil_fato (empresa_id, evento, origem_id, situacao),
    KEY idx_outbox_contabil_empresa (empresa_id, situacao, id)
);
