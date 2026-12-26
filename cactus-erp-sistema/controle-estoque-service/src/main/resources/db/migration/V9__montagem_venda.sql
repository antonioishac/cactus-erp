-- PRD-11: composição publicada pelas fichas "montagem na venda" (producao-service) e o que cada venda consumiu.
-- Os componentes de produto_kit_componente continuam valendo para produto sem ficha.
CREATE TABLE composicao_venda (
    id               BIGINT        NOT NULL AUTO_INCREMENT,
    empresa_id       BIGINT        NOT NULL,
    produto_id       BIGINT        NOT NULL,
    componente_id    BIGINT        NOT NULL,
    quantidade       DECIMAL(18,9) NOT NULL,
    versao           INT           NOT NULL,
    vigencia_inicio  DATE          NOT NULL,
    vigencia_fim     DATE          NULL,
    PRIMARY KEY (id),
    KEY idx_composicao_venda_produto (empresa_id, produto_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- quantidades com sinal: positivas na venda, negativas no estorno/devolução
CREATE TABLE montagem_baixa (
    id              BIGINT        NOT NULL AUTO_INCREMENT,
    origem_tipo     VARCHAR(25)   NOT NULL,
    origem_id       BIGINT        NULL,
    chave           VARCHAR(60)   NULL,
    produto_id      BIGINT        NOT NULL,
    quantidade_pai  DECIMAL(18,6) NOT NULL,
    componente_id   BIGINT        NOT NULL,
    quantidade      DECIMAL(18,6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_montagem_baixa_origem (origem_id, origem_tipo, produto_id),
    UNIQUE KEY uk_montagem_baixa_chave (chave, componente_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
