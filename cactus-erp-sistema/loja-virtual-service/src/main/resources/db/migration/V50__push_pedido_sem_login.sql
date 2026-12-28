-- Aparelho que provou, pelo token do carrinho, que pode receber o status de um pedido sem login.
CREATE TABLE push_dispositivo_pedido (
    dispositivo_id BIGINT NOT NULL,
    pedido_id      BIGINT NOT NULL,
    PRIMARY KEY (dispositivo_id, pedido_id),
    KEY idx_push_dispositivo_pedido_pedido (pedido_id),
    CONSTRAINT fk_push_pedido_dispositivo FOREIGN KEY (dispositivo_id) REFERENCES push_dispositivo (id) ON DELETE CASCADE,
    CONSTRAINT fk_push_pedido_pedido FOREIGN KEY (pedido_id) REFERENCES pedido (id) ON DELETE CASCADE
);
