-- Texto dos adicionais/opções escolhidos, para retomada de cupom, impressão e nota
ALTER TABLE CONTA_ABERTA_ITEM
    ADD COLUMN TEXTO_OPCOES VARCHAR(255) NULL;
ALTER TABLE PDV_VENDA_DETALHE
    ADD COLUMN TEXTO_OPCOES VARCHAR(255) NULL;
