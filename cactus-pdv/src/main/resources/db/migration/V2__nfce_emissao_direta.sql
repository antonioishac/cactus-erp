-- V2: NFC-e direto na SEFAZ (era sql/2026-11-01_nfce_emissao_direta.sql). Idempotente: roda igual num banco
-- que já recebeu o script antigo. Numeração da NFC-e é por TERMINAL (série própria + contador local).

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

CALL pdv_col_drop('PDV_CONFIGURACAO', 'ACBR_MONITOR_ENDERECO');
CALL pdv_col_drop('PDV_CONFIGURACAO', 'ACBR_MONITOR_PORTA');
CALL pdv_col_drop('PDV_CONFIGURACAO', 'MODULO_FISCAL_PRINCIPAL');
CALL pdv_col_drop('PDV_CONFIGURACAO', 'MODULO_FISCAL_CONTINGENCIA');
CALL pdv_col_add('PDV_CONFIGURACAO', 'NFCE_HABILITADA', "CHAR(1) NOT NULL DEFAULT 'N' COMMENT 'S=emite NFC-e | N=recibo sem documento fiscal'");
CALL pdv_col_add('PDV_CONFIGURACAO', 'NFCE_AMBIENTE', "CHAR(1) NOT NULL DEFAULT '2' COMMENT '1=Producao | 2=Homologacao'");
CALL pdv_col_add('PDV_CONFIGURACAO', 'NFCE_SERIE', "SMALLINT UNSIGNED NULL COMMENT 'Serie propria deste terminal (0-999)'");
CALL pdv_col_add('PDV_CONFIGURACAO', 'NFCE_PROXIMO_NUMERO', "INT UNSIGNED NULL COMMENT 'Proximo numero livre da serie deste terminal'");

CALL pdv_col_add('PDV_VENDA_CABECALHO', 'NFCE_SERIE', 'SMALLINT UNSIGNED NULL AFTER MENSAGEM_FISCAL');
CALL pdv_col_add('PDV_VENDA_CABECALHO', 'NFCE_NUMERO', 'INT UNSIGNED NULL AFTER NFCE_SERIE');
CALL pdv_col_add('PDV_VENDA_CABECALHO', 'NFCE_TIPO_EMISSAO', "CHAR(1) NULL COMMENT '1=Normal | 9=Contingencia offline' AFTER NFCE_NUMERO");
CALL pdv_col_add('PDV_VENDA_CABECALHO', 'NFCE_DATA_HORA_EMISSAO', 'DATETIME NULL AFTER NFCE_TIPO_EMISSAO');
CALL pdv_col_add('PDV_VENDA_CABECALHO', 'CODIGO_STATUS_SEFAZ', "VARCHAR(3) NULL COMMENT 'cStat do ultimo retorno' AFTER NFCE_DATA_HORA_EMISSAO");
ALTER TABLE PDV_VENDA_CABECALHO MODIFY COLUMN STATUS_FISCAL CHAR(1) NULL COMMENT 'N=Nao habilitada (recibo) | E=Autorizada | O=Contingencia offline aguardando transmissao | R=Rejeitada (requer correcao) | D=Denegada | P=Pendente (falha antes de assinar) | C=Venda cancelada antes da emissao';
CALL pdv_idx_add('PDV_VENDA_CABECALHO', 'idx_pdv_venda_status_fiscal', 'KEY idx_pdv_venda_status_fiscal (STATUS_FISCAL)');
CALL pdv_idx_add('PDV_VENDA_CABECALHO', 'idx_pdv_venda_chave_acesso', 'KEY idx_pdv_venda_chave_acesso (CHAVE_ACESSO_FISCAL)');

-- ---------------------------------------------------------------- XML (guarda obrigatória)
-- Separado do cabeçalho: dezenas de KB por cupom. XML_LOTE_ASSINADO é o documento exato que foi (ou será, na
-- contingência offline) transmitido — a NFC-e offline tem que ir à SEFAZ idêntica ao que foi impresso.
CREATE TABLE IF NOT EXISTS PDV_NFCE_XML (
    ID_PDV_VENDA_CABECALHO INT UNSIGNED  NOT NULL,
    XML_LOTE_ASSINADO      MEDIUMTEXT    NOT NULL COMMENT 'enviNFe assinado (tpEmis 1 ou 9)',
    XML_PROCESSADO         MEDIUMTEXT    NULL     COMMENT 'nfeProc (NFC-e + protocolo) apos autorizacao',
    XML_CANCELAMENTO       MEDIUMTEXT    NULL     COMMENT 'procEventoNFe do cancelamento',
    QR_CODE                VARCHAR(1000) NOT NULL COMMENT 'URL do QR Code v3 impresso no DANFE',
    URL_CONSULTA           VARCHAR(250)  NULL     COMMENT 'urlChave impressa no DANFE',
    DATA_CRIACAO           DATETIME      NOT NULL,
    PRIMARY KEY (ID_PDV_VENDA_CABECALHO),
    CONSTRAINT fk_PDV_NFCE_XML_VENDA FOREIGN KEY (ID_PDV_VENDA_CABECALHO) REFERENCES PDV_VENDA_CABECALHO (ID)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- ---------------------------------------------------------------- números a regularizar
-- Número de NFC-e que não ficou com o cupom: (a) transmitido sem resposta (timeout) e substituído por uma NFC-e em
-- contingência offline com outro número — se a SEFAZ o autorizou, tem de ser cancelado por substituição (evento
-- 110112); se não, inutilizado (ou só registrado nas UFs que dispensam: Ajuste SINIEF 38/2026); (b) reservado e
-- abandonado por falha antes da assinatura.
-- ---------------------------------------------------------------- números a regularizar
-- Número de NFC-e que não ficou com o cupom: (a) transmitido sem resposta (timeout) e substituído por uma NFC-e em
-- contingência offline com outro número — se a SEFAZ o autorizou, tem de ser cancelado por substituição (evento
-- 110112); se não, inutilizado (ou só registrado nas UFs que dispensam: Ajuste SINIEF 38/2026); (b) reservado e
-- abandonado por falha antes da assinatura.
CREATE TABLE IF NOT EXISTS PDV_NFCE_NUMERO_PENDENTE (
    ID                     INT UNSIGNED NOT NULL AUTO_INCREMENT,
    ID_PDV_CAIXA           INT UNSIGNED NOT NULL,
    ID_PDV_VENDA_CABECALHO INT UNSIGNED NULL     COMMENT 'Cupom que ficou com outro numero (a NFC-e substituta)',
    AMBIENTE               CHAR(1)      NOT NULL COMMENT '1=Producao | 2=Homologacao',
    SERIE                  SMALLINT UNSIGNED NOT NULL,
    NUMERO                 INT UNSIGNED NOT NULL,
    CHAVE_ACESSO           VARCHAR(44)  NULL     COMMENT 'Chave da tentativa sem resposta (nula = nunca transmitido)',
    SITUACAO               CHAR(1)      NOT NULL DEFAULT 'V' COMMENT 'V=Verificar na SEFAZ | S=Cancelada por substituicao | I=Inutilizado | D=Dispensado pela UF | E=Erro (ver mensagem)',
    PROTOCOLO              VARCHAR(30)  NULL,
    MENSAGEM               VARCHAR(500) NULL,
    TENTATIVAS             INT UNSIGNED NOT NULL DEFAULT 0,
    DATA_REGISTRO          DATETIME     NOT NULL,
    DATA_RESOLUCAO         DATETIME     NULL,
    PRIMARY KEY (ID),
    UNIQUE KEY uk_PDV_NFCE_NUMERO_PENDENTE (ID_PDV_CAIXA, SERIE, NUMERO),
    KEY idx_PDV_NFCE_NUMERO_PENDENTE_SITUACAO (SITUACAO),
    CONSTRAINT fk_PDV_NFCE_NUMERO_PENDENTE_CAIXA FOREIGN KEY (ID_PDV_CAIXA) REFERENCES PDV_CAIXA (ID),
    CONSTRAINT fk_PDV_NFCE_NUMERO_PENDENTE_VENDA FOREIGN KEY (ID_PDV_VENDA_CABECALHO) REFERENCES PDV_VENDA_CABECALHO (ID)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;


DROP PROCEDURE IF EXISTS pdv_col_add;
DROP PROCEDURE IF EXISTS pdv_col_drop;
DROP PROCEDURE IF EXISTS pdv_idx_add;
DROP PROCEDURE IF EXISTS pdv_fk_add;
