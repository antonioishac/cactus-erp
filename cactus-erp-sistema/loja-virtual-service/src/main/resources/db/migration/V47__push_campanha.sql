-- PUSH-3: campanhas de marketing e limites por loja.
CREATE TABLE push_campanha (
    id BIGINT NOT NULL AUTO_INCREMENT, loja_id BIGINT NOT NULL, titulo VARCHAR(100) NOT NULL, texto VARCHAR(250) NOT NULL,
    imagem_url VARCHAR(500) NULL, destino_tipo VARCHAR(10) NOT NULL, destino_id BIGINT NULL,
    segmento VARCHAR(15) NOT NULL, segmento_valor VARCHAR(80) NULL, agendada_para DATETIME(6) NOT NULL,
    situacao VARCHAR(10) NOT NULL, enviada_em DATETIME(6) NULL, destinatarios INT NOT NULL,
    data_criacao DATETIME(6) NOT NULL, data_atualizacao DATETIME(6) NOT NULL, criado_por VARCHAR(100) NULL, atualizado_por VARCHAR(100) NULL, PRIMARY KEY (id),
    KEY ix_push_campanha_loja (loja_id, id), KEY ix_push_campanha_agenda (situacao, agendada_para),
    CONSTRAINT fk_push_campanha_loja FOREIGN KEY (loja_id) REFERENCES loja (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE push_limite (
    id BIGINT NOT NULL AUTO_INCREMENT, loja_id BIGINT NOT NULL, por_dia INT NOT NULL, por_semana INT NOT NULL,
    silencio_de INT NOT NULL, silencio_ate INT NOT NULL,
    data_criacao DATETIME(6) NOT NULL, data_atualizacao DATETIME(6) NOT NULL, criado_por VARCHAR(100) NULL, atualizado_por VARCHAR(100) NULL, PRIMARY KEY (id),
    UNIQUE KEY uk_push_limite_loja (loja_id),
    CONSTRAINT fk_push_limite_loja FOREIGN KEY (loja_id) REFERENCES loja (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
