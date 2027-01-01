-- Identidade deste banco no envio ao ERP. Os ids locais recomeçam quando o banco é recriado; o sufixo
-- entra no dispositivoId para o ERP não confundir o registro novo com um já recebido.
-- Banco que já enfileirou envios fica sem sufixo: mantém o nome com que o ERP já o conhece.
CREATE TABLE SINCRONIZACAO_INSTALACAO (
    ID        TINYINT     NOT NULL,
    SUFIXO    VARCHAR(6)  NOT NULL,
    CRIADO_EM DATETIME    NOT NULL,
    PRIMARY KEY (ID)
);

INSERT INTO SINCRONIZACAO_INSTALACAO (ID, SUFIXO, CRIADO_EM)
SELECT 1, IF(EXISTS (SELECT 1 FROM SINCRONIZACAO_ENVIO), '', SUBSTRING(SHA2(CONCAT(UUID(), RAND()), 256), 1, 6)), NOW();
