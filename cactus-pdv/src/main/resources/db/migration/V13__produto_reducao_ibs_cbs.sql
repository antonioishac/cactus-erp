-- IBS/CBS CST 200 (redução de alíquota): pRedAliq do cClassTrib, vindo do ERP. Nulos = NFC-e sem o grupo UB (aviso).
ALTER TABLE PRODUTO
    ADD COLUMN PERC_REDUCAO_IBS DECIMAL(7,4) NULL,
    ADD COLUMN PERC_REDUCAO_CBS DECIMAL(7,4) NULL;

-- Produtos já importados não trazem os percentuais: força a releitura completa de produtos no próximo pull.
UPDATE SINCRONIZACAO_CURSOR SET CURSOR_ATUAL = NULL WHERE ENTIDADE = 'PRODUTO';
