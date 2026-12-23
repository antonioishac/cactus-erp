-- Reforma Tributária (IBS/CBS) na NFC-e: CST e cClassTrib "resolvidos padrão" do produto, vindos do ERP
-- (cadastro-base-service: cst_ibs_cbs_padrao / classificacao_ibs_cbs_padrao -> sincronizacao-service).
-- Nulos = produto sem classificação: a NFC-e sai sem o grupo UB e o PDV registra aviso (nunca bloqueia a venda em 2026).
ALTER TABLE PRODUTO
    ADD COLUMN CST_IBS_CBS CHAR(3) NULL,
    ADD COLUMN CLASSIFICACAO_IBS_CBS CHAR(6) NULL;
