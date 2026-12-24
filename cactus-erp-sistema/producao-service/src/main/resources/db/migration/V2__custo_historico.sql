CREATE TABLE custo_historico (
    id               BIGINT        NOT NULL AUTO_INCREMENT,
    empresa_id       BIGINT        NOT NULL,
    ficha_id         BIGINT        NOT NULL,
    produto_id       BIGINT        NOT NULL,
    quantidade       DECIMAL(18,6) NOT NULL,
    custo_total      DECIMAL(18,6) NOT NULL,
    custo_unitario   DECIMAL(18,6) NOT NULL,
    completo         BOOLEAN       NOT NULL,
    data_criacao     DATETIME(6)   NOT NULL,
    data_atualizacao DATETIME(6)   NOT NULL,
    criado_por       VARCHAR(100)  NULL,
    atualizado_por   VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_custo_historico_ficha FOREIGN KEY (ficha_id) REFERENCES ficha_tecnica (id) ON DELETE CASCADE,
    INDEX idx_custo_historico_ficha (ficha_id, data_criacao)
) ENGINE=InnoDB;
