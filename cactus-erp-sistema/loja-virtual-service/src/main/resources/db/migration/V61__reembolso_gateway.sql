-- Pedidos de reembolso enviados ao gateway fora da transação. A vaga (pagamento, já reembolsado) é única:
-- o mesmo trecho do valor nunca vai duas vezes ao gateway com chaves diferentes.
CREATE TABLE reembolso_gateway (
    id BIGINT NOT NULL AUTO_INCREMENT,
    pagamento_id BIGINT NOT NULL,
    pedido_id BIGINT NOT NULL,
    ja_reembolsado DECIMAL(18,2) NOT NULL,
    valor DECIMAL(18,2) NOT NULL,
    situacao VARCHAR(12) NOT NULL,
    atualizado_em DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_reembolso_gateway_vaga (pagamento_id, ja_reembolsado),
    KEY ix_reembolso_gateway_pedido (pedido_id),
    CONSTRAINT fk_reembolso_gateway_pagamento FOREIGN KEY (pagamento_id) REFERENCES pagamento_pedido (id)
);
