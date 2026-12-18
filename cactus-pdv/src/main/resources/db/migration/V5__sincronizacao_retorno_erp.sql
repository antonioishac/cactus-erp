-- Retorno do ERP: o envelope aceito (STATUS = 'E') não garante que o módulo de destino aplicou.
-- RESULTADO_ERP = 'X' quando o ERP aceitou o envio e depois recusou (ex.: cadastro incompleto);
-- MOTIVO_ERP traz o motivo. DATA_TENTATIVA permite reenviar rejeitados com intervalo.
ALTER TABLE SINCRONIZACAO_ENVIO
    ADD COLUMN RESULTADO_ERP CHAR(1) DEFAULT NULL COMMENT 'X = ERP aceitou o envelope e recusou na aplicação',
    ADD COLUMN MOTIVO_ERP VARCHAR(500) DEFAULT NULL,
    ADD COLUMN DATA_TENTATIVA DATETIME DEFAULT NULL COMMENT 'Última tentativa de envio';
