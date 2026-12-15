-- Carta de Correção Eletrônica (CC-e, evento 110110) da NF-e. Toda tentativa fica registrada (trilha de auditoria);
-- a sequência (nSeqEvento, 1 a 20) só avança com carta HOMOLOGADA, então tentativas rejeitadas repetem o número.
CREATE TABLE carta_correcao_nfe (
    id                  BIGINT        NOT NULL AUTO_INCREMENT,
    nota_fiscal_id      BIGINT        NOT NULL,
    sequencia           SMALLINT      NOT NULL,
    texto               VARCHAR(1000) NOT NULL,
    situacao            VARCHAR(15)   NOT NULL COMMENT 'HOMOLOGADA | REJEITADA',
    protocolo           VARCHAR(20)   NULL,
    codigo_status_sefaz VARCHAR(3)    NULL,
    mensagem_sefaz      VARCHAR(500)  NULL,
    data_registro       DATETIME(6)   NULL,
    xml_evento          TEXT          NULL COMMENT 'retorno do evento 110110 pela SEFAZ',
    data_criacao        DATETIME(6)   NOT NULL,
    data_atualizacao    DATETIME(6)   NOT NULL,
    criado_por          VARCHAR(100)  NULL,
    atualizado_por      VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    KEY idx_carta_correcao_nota (nota_fiscal_id, situacao, sequencia),
    CONSTRAINT fk_carta_correcao_nota FOREIGN KEY (nota_fiscal_id) REFERENCES nota_fiscal_eletronica (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
