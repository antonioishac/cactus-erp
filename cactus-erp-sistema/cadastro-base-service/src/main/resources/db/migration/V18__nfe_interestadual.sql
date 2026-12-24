-- NF-e interestadual: DIFAL (aliquota interna e FCP da UF de destino), credito do Simples e operacoes fiscais usadas
-- pelo fiscal-service. Nenhum valor e semeado: faltando o dado, a emissao e recusada.
ALTER TABLE icms_configuracao
    ADD COLUMN aliquota_interna_destino DECIMAL(18,6) NULL COMMENT 'pICMSUFDest (DIFAL)',
    ADD COLUMN percentual_fcp_destino   DECIMAL(18,6) NULL COMMENT 'pFCPUFDest; nulo = sem FCP';

ALTER TABLE empresa_configuracao_fiscal
    ADD COLUMN operacao_fiscal_venda_id                BIGINT NULL COMMENT 'NF-e interna com ST/reducao/credito SN',
    ADD COLUMN operacao_fiscal_interestadual_id        BIGINT NULL COMMENT 'destinatario contribuinte (CFOP 6xxx)',
    ADD COLUMN operacao_fiscal_interestadual_nc_id     BIGINT NULL COMMENT 'destinatario nao contribuinte (ex.: 6108)',
    ADD COLUMN percentual_credito_sn                   DECIMAL(7,4) NULL COMMENT 'pCredSN (CSOSN 101/201), muda mes a mes';
