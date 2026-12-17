-- Produto restrito por idade (vem do ERP: bebida alcoólica, tabaco). O quiosque chama o atendente para conferir.
ALTER TABLE PRODUTO
    ADD COLUMN EXIGE_VERIFICACAO_IDADE CHAR(1) NOT NULL DEFAULT 'N';
