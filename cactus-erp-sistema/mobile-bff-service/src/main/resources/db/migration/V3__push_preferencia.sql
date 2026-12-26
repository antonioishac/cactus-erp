-- Preferências de notificação por usuário e empresa; guarda também o que ficou retido pelo silêncio/agrupamento.
CREATE TABLE push_preferencia (
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    empresa_id       BIGINT       NOT NULL,
    usuario_id       BIGINT       NOT NULL,
    desligadas       VARCHAR(200) NOT NULL DEFAULT '',
    silencio_inicio  TIME         NULL,
    silencio_fim     TIME         NULL,
    agrupar_minutos  INT          NOT NULL DEFAULT 0,
    ultimo_aviso     DATETIME(6)  NULL,
    pendente_desde   DATETIME(6)  NULL,
    resumo_pendente  VARCHAR(300) NULL,
    data_criacao     DATETIME(6)  NOT NULL,
    data_atualizacao DATETIME(6)  NOT NULL,
    criado_por       VARCHAR(100) NULL,
    atualizado_por   VARCHAR(100) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_push_preferencia (empresa_id, usuario_id)
) ENGINE = InnoDB;
