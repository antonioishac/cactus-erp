-- Agente de qualidade de cadastro: correções SUGERIDAS para produtos (NCM, GTIN, descrição, unidade, marca, categoria)
-- e alertas de duplicidade provável. O agente só PROPÕE; quem aplica (PATCH do cadastro-base, com o token de quem
-- aceitou) é a decisão humana. Duplicados nunca são mesclados: ficam sem valor sugerido, só sinalizados.

CREATE TABLE qualidade_sugestao (
    id                  BIGINT        NOT NULL AUTO_INCREMENT,
    empresa_id          BIGINT        NOT NULL,
    execucao_id         BIGINT        NULL,
    produto_id          BIGINT        NOT NULL,
    produto_nome        VARCHAR(255)  NOT NULL,
    tipo                VARCHAR(24)   NOT NULL,
    campo               VARCHAR(12)   NULL,
    valor_atual         VARCHAR(255)  NULL,
    valor_sugerido      VARCHAR(255)  NULL,
    id_sugerido         BIGINT        NULL,
    origem              VARCHAR(8)    NOT NULL,
    relacionados        VARCHAR(255)  NULL,
    justificativa       VARCHAR(600)  NOT NULL,
    situacao            VARCHAR(12)   NOT NULL,
    decidido_por        VARCHAR(100)  NULL,
    decidido_em         DATETIME(6)   NULL,
    motivo              VARCHAR(500)  NULL,
    erro_aplicacao      VARCHAR(500)  NULL,
    data_criacao        DATETIME(6)   NOT NULL,
    data_atualizacao    DATETIME(6)   NOT NULL,
    criado_por          VARCHAR(100)  NULL,
    atualizado_por      VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    KEY idx_qualidade_sugestao_lista (empresa_id, situacao, tipo, id),
    KEY idx_qualidade_sugestao_produto (empresa_id, produto_id, situacao),
    CONSTRAINT fk_qualidade_sugestao_execucao FOREIGN KEY (execucao_id) REFERENCES agente_execucao (id) ON DELETE SET NULL
) ENGINE = InnoDB;
