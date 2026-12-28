-- Lembrete de carrinho (LGPD): o e-mail só é usado se o comprador o informou para isso (data do consentimento), o link
-- do e-mail tem token próprio (recuperar / descadastrar) e quem se descadastra fica numa lista só com o hash do e-mail.
ALTER TABLE carrinho
    ADD COLUMN lembrete_consentimento_em DATETIME(6) NULL AFTER email,
    ADD COLUMN lembrete_token CHAR(36) NULL AFTER lembrete_consentimento_em,
    ADD UNIQUE KEY uk_carrinho_lembrete_token (lembrete_token);

CREATE TABLE carrinho_email_descadastro (
    loja_id BIGINT NOT NULL,
    email_hash CHAR(64) NOT NULL,
    data_criacao DATETIME(6) NOT NULL,
    PRIMARY KEY (loja_id, email_hash),
    CONSTRAINT fk_descadastro_loja FOREIGN KEY (loja_id) REFERENCES loja (id)
);

ALTER TABLE notificacao_loja ADD KEY idx_notificacao_destinatario_evento (destinatario, evento, data_criacao);
