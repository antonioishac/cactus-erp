-- REL-06: exportação em segundo plano e agendamento (frequencia NULL = pedido avulso).
CREATE TABLE exportacao_relatorio (
    id               BIGINT        NOT NULL AUTO_INCREMENT,
    empresa_id       BIGINT        NOT NULL,
    usuario_id       BIGINT        NOT NULL,
    modelo           VARCHAR(40)   NOT NULL,
    formato          VARCHAR(10)   NOT NULL,
    pedido           VARCHAR(4000) NOT NULL,
    com_custo        BIT(1)        NOT NULL,
    frequencia       VARCHAR(10)   NULL,
    situacao         VARCHAR(10)   NOT NULL,
    proxima_execucao DATETIME(6)   NULL,
    gerado_em        DATETIME(6)   NULL,
    erro             VARCHAR(500)  NULL,
    conteudo         LONGBLOB      NULL,
    data_criacao     DATETIME(6)   NOT NULL,
    data_atualizacao DATETIME(6)   NOT NULL,
    criado_por       VARCHAR(100)  NULL,
    atualizado_por   VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    KEY idx_exportacao_dono (empresa_id, usuario_id),
    KEY idx_exportacao_fila (proxima_execucao)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
