-- PUSH-4: automações de marketing por loja (sem linha = desligada).
CREATE TABLE push_automacao (
    id BIGINT NOT NULL AUTO_INCREMENT, loja_id BIGINT NOT NULL, tipo VARCHAR(20) NOT NULL, ativa BIT NOT NULL,
    titulo VARCHAR(100) NOT NULL, texto VARCHAR(250) NOT NULL, prazo INT NOT NULL,
    data_criacao DATETIME(6) NOT NULL, data_atualizacao DATETIME(6) NOT NULL, criado_por VARCHAR(100) NULL, atualizado_por VARCHAR(100) NULL, PRIMARY KEY (id),
    UNIQUE KEY uk_push_automacao (loja_id, tipo),
    CONSTRAINT fk_push_automacao_loja FOREIGN KEY (loja_id) REFERENCES loja (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
