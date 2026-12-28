-- PUSH-1: aparelhos do app e notificações (a mesma linha é a central e a outbox).
CREATE TABLE push_dispositivo (
    id BIGINT NOT NULL AUTO_INCREMENT, loja_id BIGINT NOT NULL, cliente_loja_id BIGINT NULL,
    token VARCHAR(512) NOT NULL, token_hash CHAR(64) NOT NULL, plataforma VARCHAR(10) NOT NULL,
    aceita_marketing BIT NOT NULL, consentimento_em DATETIME(6) NULL, revogado_em DATETIME(6) NULL, ativo BIT NOT NULL,
    data_criacao DATETIME(6) NOT NULL, data_atualizacao DATETIME(6) NOT NULL, criado_por VARCHAR(100) NULL, atualizado_por VARCHAR(100) NULL, PRIMARY KEY (id),
    UNIQUE KEY uk_push_dispositivo (loja_id, token_hash), KEY ix_push_dispositivo_cliente (cliente_loja_id),
    CONSTRAINT fk_push_dispositivo_loja FOREIGN KEY (loja_id) REFERENCES loja (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE push_notificacao (
    id BIGINT NOT NULL AUTO_INCREMENT, dispositivo_id BIGINT NOT NULL, campanha_id BIGINT NULL, chave VARCHAR(60) NOT NULL,
    titulo VARCHAR(100) NOT NULL, texto VARCHAR(250) NOT NULL, imagem_url VARCHAR(500) NULL,
    destino_tipo VARCHAR(10) NOT NULL, destino_id BIGINT NULL, situacao VARCHAR(10) NOT NULL, tentativas INT NOT NULL,
    ultimo_erro VARCHAR(300) NULL, data_envio DATETIME(6) NULL, lida_em DATETIME(6) NULL,
    data_criacao DATETIME(6) NOT NULL, data_atualizacao DATETIME(6) NOT NULL, criado_por VARCHAR(100) NULL, atualizado_por VARCHAR(100) NULL, PRIMARY KEY (id),
    UNIQUE KEY uk_push_notificacao (dispositivo_id, chave), KEY ix_push_notificacao_envio (situacao, id),
    KEY ix_push_notificacao_campanha (campanha_id),
    CONSTRAINT fk_push_notificacao_disp FOREIGN KEY (dispositivo_id) REFERENCES push_dispositivo (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
