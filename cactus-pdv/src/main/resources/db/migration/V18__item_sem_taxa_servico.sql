-- Item que nao entra na base da taxa de servico (couvert)
ALTER TABLE CONTA_ABERTA_ITEM
    ADD COLUMN SEM_TAXA_SERVICO CHAR(1) NOT NULL DEFAULT 'N';
