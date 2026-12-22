-- Agente de preço/margem: reajustes e promoções SUGERIDOS. O agente só PROPÕE; quem altera o preço (via API do
-- cadastro-base, com o token de quem aceitou) é a decisão humana. Guarda custo, preços e margens para auditoria.

CREATE TABLE preco_sugestao (
    id                  BIGINT        NOT NULL AUTO_INCREMENT,
    empresa_id          BIGINT        NOT NULL,
    execucao_id         BIGINT        NULL,
    produto_id          BIGINT        NOT NULL,
    produto_nome        VARCHAR(255)  NOT NULL,
    tipo                VARCHAR(20)   NOT NULL,
    custo_efetivo       DECIMAL(18,6) NOT NULL,
    preco_atual         DECIMAL(18,6) NOT NULL,
    preco_sugerido      DECIMAL(18,6) NOT NULL,
    margem_atual        DECIMAL(7,4)  NOT NULL,
    margem_sugerida     DECIMAL(7,4)  NOT NULL,
    quantidade_parada   DECIMAL(18,6) NULL,
    justificativa       VARCHAR(600)  NOT NULL,
    comentario_modelo   VARCHAR(300)  NULL,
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
    KEY idx_preco_sugestao_lista (empresa_id, situacao, tipo, id),
    KEY idx_preco_sugestao_produto (empresa_id, produto_id, situacao),
    CONSTRAINT fk_preco_sugestao_execucao FOREIGN KEY (execucao_id) REFERENCES agente_execucao (id) ON DELETE SET NULL
) ENGINE = InnoDB;
