-- Fila ao vivo do autoatendimento: o quiosque registra o pedido de liberação e outro terminal da loja (mesmo banco)
-- pode liberar ou negar sem ir até o quiosque. STATUS: P pendente | L liberada | N negada | X encerrada no quiosque.
CREATE TABLE IF NOT EXISTS PDV_PEDIDO_ASSISTENCIA (
    ID BIGINT NOT NULL AUTO_INCREMENT,
    DATA_PEDIDO DATETIME NOT NULL,
    CAIXA VARCHAR(60) DEFAULT NULL,
    TIPO VARCHAR(30) NOT NULL,
    MOTIVO VARCHAR(300) NOT NULL,
    STATUS CHAR(1) NOT NULL DEFAULT 'P',
    ATENDENTE VARCHAR(60) DEFAULT NULL,
    DATA_RESPOSTA DATETIME DEFAULT NULL,
    PRIMARY KEY (ID),
    KEY IDX_PDV_PEDIDO_ASSISTENCIA_STATUS (STATUS, DATA_PEDIDO)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
