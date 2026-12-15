-- Aviso ao lojista (e-mail de contato da loja) sobre a mensalidade: gerada e vencida, uma vez cada por mensalidade.
ALTER TABLE notificacao_loja
    ADD COLUMN mensalidade_id BIGINT NULL AFTER carrinho_id,
    ADD UNIQUE KEY uk_notificacao_mensalidade_evento (mensalidade_id, evento);
