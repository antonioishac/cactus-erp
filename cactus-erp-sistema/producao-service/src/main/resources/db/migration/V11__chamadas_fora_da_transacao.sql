-- Liberar/concluir/cancelar ordem chamam o estoque fora de transação; a marca impede operações concorrentes.
ALTER TABLE ordem_producao ADD COLUMN transicao_iniciada_em DATETIME(6) NULL;

-- Composição de venda que o estoque ainda não confirmou ter recebido.
CREATE TABLE composicao_pendente (
    empresa_id BIGINT   NOT NULL,
    produto_id BIGINT   NOT NULL,
    token      CHAR(36) NOT NULL,
    PRIMARY KEY (empresa_id, produto_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
