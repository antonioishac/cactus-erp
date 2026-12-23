-- Autorização gerencial por cartão de identificação (crachá) + senha.
-- CRACHA_HASH guarda só o HMAC-SHA256 (hex) do código do crachá — nunca o código em claro. Fica só no PDV
-- (a sincronização de operadores do ERP não toca nesta coluna). UNIQUE: um crachá pertence a um operador.
ALTER TABLE PDV_OPERADOR
    ADD COLUMN CRACHA_HASH CHAR(64) DEFAULT NULL COMMENT 'HMAC-SHA256 do código do crachá de autorização gerencial',
    ADD UNIQUE KEY UK_PDV_OPERADOR_CRACHA (CRACHA_HASH);

-- Rastro de toda tentativa de autorização gerencial: quem autorizou, por qual método, para qual ação e o resultado.
CREATE TABLE IF NOT EXISTS PDV_AUTORIZACAO_GERENCIAL (
    ID BIGINT NOT NULL AUTO_INCREMENT,
    DATA_HORA DATETIME NOT NULL,
    ACAO VARCHAR(300) NOT NULL,
    METODO VARCHAR(20) NOT NULL COMMENT 'LOGIN_SENHA | CRACHA_SENHA',
    RESULTADO CHAR(1) NOT NULL COMMENT 'A = autorizada | N = negada | B = bloqueada por excesso de tentativas',
    MOTIVO_NEGACAO VARCHAR(120) DEFAULT NULL,
    ID_OPERADOR_AUTORIZADOR BIGINT DEFAULT NULL,
    LOGIN_AUTORIZADOR VARCHAR(60) DEFAULT NULL,
    OPERADOR_SOLICITANTE VARCHAR(60) DEFAULT NULL,
    CAIXA VARCHAR(60) DEFAULT NULL,
    ID_PDV_VENDA_CABECALHO BIGINT DEFAULT NULL,
    PRIMARY KEY (ID),
    KEY IDX_PDV_AUTORIZACAO_DATA (DATA_HORA),
    KEY IDX_PDV_AUTORIZACAO_AUTORIZADOR (ID_OPERADOR_AUTORIZADOR, DATA_HORA)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
