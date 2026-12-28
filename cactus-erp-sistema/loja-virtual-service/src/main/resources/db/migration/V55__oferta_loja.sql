-- Ofertas de delivery: preço por dia/horário (happy hour) e combos.
CREATE TABLE oferta_loja (
    id                  BIGINT        NOT NULL AUTO_INCREMENT,
    loja_id             BIGINT        NOT NULL,
    tipo                VARCHAR(10)   NOT NULL COMMENT 'HORARIO | COMBO',
    nome                VARCHAR(80)   NOT NULL,
    situacao            CHAR(1)       NOT NULL,
    dias_semana         VARCHAR(20)   NULL COMMENT '1=segunda .. 7=domingo; vazio = todos',
    hora_inicio         TIME          NULL,
    hora_fim            TIME          NULL COMMENT 'menor que o inicio = vira a noite',
    data_inicio         DATE          NULL,
    data_fim            DATE          NULL,
    desconto_percentual DECIMAL(5,2)  NULL,
    preco_combo         DECIMAL(18,2) NULL,
    produto_loja_id     BIGINT        NULL,
    categoria_loja_id   BIGINT        NULL,
    itens_json          TEXT          NULL,
    data_criacao        DATETIME(6)   NOT NULL,
    data_atualizacao    DATETIME(6)   NOT NULL,
    criado_por          VARCHAR(100)  NULL,
    atualizado_por      VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    KEY idx_oferta_loja (loja_id, situacao)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- Acréscimo das opções escolhidas: permite recalcular o preço do item no servidor.
ALTER TABLE item_carrinho ADD COLUMN acrescimo DECIMAL(18,6) NULL;
