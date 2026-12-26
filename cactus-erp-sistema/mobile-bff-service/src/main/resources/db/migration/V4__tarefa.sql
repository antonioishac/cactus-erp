-- Tarefas de chão de loja (INO-08). A foto fica à parte para não pesar na listagem.
CREATE TABLE tarefa (
    id               BIGINT        NOT NULL AUTO_INCREMENT,
    empresa_id       BIGINT        NOT NULL,
    tipo             VARCHAR(20)   NOT NULL,
    status           VARCHAR(12)   NOT NULL,
    titulo           VARCHAR(160)  NOT NULL,
    instrucao        VARCHAR(500)  NULL,
    codigos          VARCHAR(500)  NULL,
    responsavel_id   BIGINT        NULL,
    responsavel_nome VARCHAR(120)  NULL,
    prazo            DATE          NULL,
    codigo_lido      VARCHAR(60)   NULL,
    quantidade       DECIMAL(15,3) NULL,
    observacao       VARCHAR(500)  NULL,
    concluida_em     DATETIME(6)   NULL,
    concluida_por    BIGINT        NULL,
    tem_foto         BOOLEAN       NOT NULL DEFAULT FALSE,
    versao           BIGINT        NOT NULL DEFAULT 0,
    data_criacao     DATETIME(6)   NOT NULL,
    data_atualizacao DATETIME(6)   NOT NULL,
    criado_por       VARCHAR(100)  NULL,
    atualizado_por   VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    KEY ix_tarefa_lista (empresa_id, status, responsavel_id)
) ENGINE = InnoDB;

CREATE TABLE tarefa_foto (
    tarefa_id BIGINT     NOT NULL,
    conteudo  MEDIUMBLOB NOT NULL,
    PRIMARY KEY (tarefa_id),
    CONSTRAINT fk_tarefa_foto FOREIGN KEY (tarefa_id) REFERENCES tarefa (id)
) ENGINE = InnoDB;
