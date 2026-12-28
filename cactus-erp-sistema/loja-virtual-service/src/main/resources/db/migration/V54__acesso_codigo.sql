-- Código de 6 dígitos que acompanha o link de acesso (login no app sem colar o link).
ALTER TABLE acesso_cliente
    ADD COLUMN codigo_hash CHAR(64) NULL,
    ADD COLUMN tentativas  INT      NOT NULL DEFAULT 0;
