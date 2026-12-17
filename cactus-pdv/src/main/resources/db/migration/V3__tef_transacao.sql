-- V3: TEF (era sql/2026-12-13_tef_transacao.sql). Idempotente como a V2.
-- TEF: maquina de estados persistida da transacao de cartao/PIX + dados de adquirencia no pagamento.
-- Regra de ouro: a linha nasce ANTES de falar com o TEF (INICIADA) e cada mudanca de estado e commitada na hora,
-- para que, apos queda de energia/crash, a reabertura saiba o que ficou pendente de confirmacao (CNF) ou desfazimento (NCN).

-- Ajudantes para que a migração rode igual em banco novo e em banco onde o script antigo (sql/) já foi aplicado.
DROP PROCEDURE IF EXISTS pdv_col_add;
DROP PROCEDURE IF EXISTS pdv_col_drop;
DROP PROCEDURE IF EXISTS pdv_idx_add;
DROP PROCEDURE IF EXISTS pdv_fk_add;

DELIMITER //
CREATE PROCEDURE pdv_col_add(IN tabela VARCHAR(64), IN coluna VARCHAR(64), IN definicao TEXT)
BEGIN
    IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS
                   WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = tabela AND COLUMN_NAME = coluna) THEN
        SET @ddl = CONCAT('ALTER TABLE `', tabela, '` ADD COLUMN `', coluna, '` ', definicao);
        PREPARE s FROM @ddl; EXECUTE s; DEALLOCATE PREPARE s;
    END IF;
END//

CREATE PROCEDURE pdv_col_drop(IN tabela VARCHAR(64), IN coluna VARCHAR(64))
BEGIN
    IF EXISTS (SELECT 1 FROM information_schema.COLUMNS
               WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = tabela AND COLUMN_NAME = coluna) THEN
        SET @ddl = CONCAT('ALTER TABLE `', tabela, '` DROP COLUMN `', coluna, '`');
        PREPARE s FROM @ddl; EXECUTE s; DEALLOCATE PREPARE s;
    END IF;
END//

CREATE PROCEDURE pdv_idx_add(IN tabela VARCHAR(64), IN indice VARCHAR(64), IN definicao TEXT)
BEGIN
    IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS
                   WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = tabela AND INDEX_NAME = indice) THEN
        SET @ddl = CONCAT('ALTER TABLE `', tabela, '` ADD ', definicao);
        PREPARE s FROM @ddl; EXECUTE s; DEALLOCATE PREPARE s;
    END IF;
END//

CREATE PROCEDURE pdv_fk_add(IN tabela VARCHAR(64), IN restricao VARCHAR(64), IN definicao TEXT)
BEGIN
    IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS
                   WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = tabela AND CONSTRAINT_NAME = restricao
                     AND CONSTRAINT_TYPE = 'FOREIGN KEY') THEN
        SET @ddl = CONCAT('ALTER TABLE `', tabela, '` ADD ', definicao);
        PREPARE s FROM @ddl; EXECUTE s; DEALLOCATE PREPARE s;
    END IF;
END//
DELIMITER ;

CREATE TABLE IF NOT EXISTS PDV_TEF_TRANSACAO (
    ID                       INT UNSIGNED  NOT NULL AUTO_INCREMENT,
    REFERENCIA               VARCHAR(40)   NOT NULL COMMENT 'Chave de idempotencia enviada ao TEF: T<cupom>-<seq>-<tentativa>',
    ID_PDV_VENDA_CABECALHO   INT UNSIGNED  NOT NULL,
    SEQUENCIA                SMALLINT UNSIGNED NOT NULL COMMENT 'Ordem do pagamento TEF dentro do cupom',
    TENTATIVA                SMALLINT UNSIGNED NOT NULL DEFAULT 1,
    ID_PDV_CAIXA             INT UNSIGNED  NULL,
    ID_PDV_OPERADOR          INT UNSIGNED  NULL,
    TIPO                     CHAR(1)       NOT NULL COMMENT 'C=Credito | D=Debito | X=PIX',
    VALOR                    DECIMAL(18,2) NOT NULL,
    PARCELAS                 SMALLINT UNSIGNED NOT NULL DEFAULT 1,
    SITUACAO                 CHAR(1)       NOT NULL COMMENT 'I=Iniciada | A=Aprovada (aguarda CNF) | N=Negada | U=Incerta (timeout/erro: resultado desconhecido) | C=Confirmada | D=Desfeita (NCN) | X=Cancelada (CNC)',
    NSU                      VARCHAR(30)   NULL COMMENT 'NSU do terminal/TEF',
    NSU_HOST                 VARCHAR(30)   NULL COMMENT 'NSU da adquirente/host',
    AUTORIZACAO              VARCHAR(20)   NULL,
    BANDEIRA                 VARCHAR(30)   NULL,
    REDE                     VARCHAR(30)   NULL COMMENT 'Adquirente/rede (Cielo, Rede, Stone, GetNet...)',
    CODIGO_RETORNO           VARCHAR(10)   NULL,
    MENSAGEM                 VARCHAR(250)  NULL,
    COMPROVANTE_LOJA         TEXT          NULL COMMENT 'Via do estabelecimento (texto devolvido pelo TEF)',
    COMPROVANTE_CLIENTE      TEXT          NULL COMMENT 'Via do cliente',
    NSU_CANCELAMENTO         VARCHAR(30)   NULL,
    COMPROVANTE_CANCELAMENTO TEXT          NULL,
    MOTIVO_CANCELAMENTO      VARCHAR(255)  NULL,
    ID_GERENTE_CANCELAMENTO  INT UNSIGNED  NULL,
    TENTATIVAS_RESOLUCAO     SMALLINT UNSIGNED NOT NULL DEFAULT 0 COMMENT 'Tentativas de CNF/NCN pendentes',
    DATA_CRIACAO             DATETIME      NOT NULL,
    DATA_ATUALIZACAO         DATETIME      NOT NULL,
    PRIMARY KEY (ID),
    UNIQUE KEY uk_pdv_tef_referencia (REFERENCIA),
    KEY idx_pdv_tef_cupom (ID_PDV_VENDA_CABECALHO),
    KEY idx_pdv_tef_situacao (SITUACAO, DATA_ATUALIZACAO),
    CONSTRAINT fk_PDV_TEF_VENDA FOREIGN KEY (ID_PDV_VENDA_CABECALHO) REFERENCES PDV_VENDA_CABECALHO (ID)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = 'Transacoes TEF (cartao/PIX) com maquina de estados. Pendentes (I/A/U) sao resolvidas na abertura do PDV.';

CALL pdv_col_add('PDV_TOTAL_TIPO_PAGAMENTO', 'ID_PDV_TEF_TRANSACAO', "INT UNSIGNED NULL COMMENT 'Transacao TEF que originou este pagamento' AFTER CARTAO_DC");
CALL pdv_col_add('PDV_TOTAL_TIPO_PAGAMENTO', 'AUTORIZACAO', 'VARCHAR(20) NULL AFTER ID_PDV_TEF_TRANSACAO');
CALL pdv_col_add('PDV_TOTAL_TIPO_PAGAMENTO', 'BANDEIRA', 'VARCHAR(30) NULL AFTER AUTORIZACAO');
CALL pdv_col_add('PDV_TOTAL_TIPO_PAGAMENTO', 'PARCELAS', 'SMALLINT UNSIGNED NULL AFTER BANDEIRA');
CALL pdv_idx_add('PDV_TOTAL_TIPO_PAGAMENTO', 'idx_pdv_total_pgto_tef', 'KEY idx_pdv_total_pgto_tef (ID_PDV_TEF_TRANSACAO)');
CALL pdv_fk_add('PDV_TOTAL_TIPO_PAGAMENTO', 'fk_TOTAL_PGTO_TEF', 'CONSTRAINT fk_TOTAL_PGTO_TEF FOREIGN KEY (ID_PDV_TEF_TRANSACAO) REFERENCES PDV_TEF_TRANSACAO (ID)');
-- REDE varchar(10) ja existe e truncaria nomes longos de adquirente
ALTER TABLE PDV_TOTAL_TIPO_PAGAMENTO MODIFY COLUMN REDE VARCHAR(30) NULL;

DROP PROCEDURE IF EXISTS pdv_col_add;
DROP PROCEDURE IF EXISTS pdv_col_drop;
DROP PROCEDURE IF EXISTS pdv_idx_add;
DROP PROCEDURE IF EXISTS pdv_fk_add;
