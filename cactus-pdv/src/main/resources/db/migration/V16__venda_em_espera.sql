-- Venda em espera: cupom continua aberto (status A), mas fora do caixa ate ser retomado
ALTER TABLE PDV_VENDA_CABECALHO
    ADD COLUMN EM_ESPERA_DESDE DATETIME NULL,
    ADD COLUMN IDENTIFICACAO_ESPERA VARCHAR(60) NULL;
