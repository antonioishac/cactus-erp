-- Comanda de producao (cozinha/bar): marca o que ja foi impresso e o cancelamento ja avisado
ALTER TABLE CONTA_ABERTA_ITEM
    ADD COLUMN ENVIADO_PRODUCAO_EM DATETIME NULL,
    ADD COLUMN CANCELAMENTO_AVISADO_EM DATETIME NULL;
