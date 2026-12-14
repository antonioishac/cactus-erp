-- Lembrete de carrinho abandonado: o visitante informa o e-mail (opcional) e, se o carrinho for abandonado por
-- inatividade, a outbox registra UM aviso por carrinho. A notificação deixa de exigir pedido.
ALTER TABLE carrinho ADD COLUMN email VARCHAR(120) NULL AFTER situacao;

ALTER TABLE notificacao_loja
    MODIFY COLUMN pedido_id BIGINT NULL,
    MODIFY COLUMN evento VARCHAR(25) NOT NULL COMMENT 'PEDIDO_CRIADO | PEDIDO_PAGO | PEDIDO_ENVIADO | PEDIDO_ENTREGUE | PEDIDO_CANCELADO | CARRINHO_ABANDONADO',
    ADD COLUMN carrinho_id BIGINT NULL AFTER pedido_id,
    ADD UNIQUE KEY uk_notificacao_carrinho_evento (carrinho_id, evento),
    ADD CONSTRAINT fk_notificacao_carrinho FOREIGN KEY (carrinho_id) REFERENCES carrinho (id);
