-- Uma venda pode ter varias NF-e ao longo do tempo (a anterior cancelada ou rejeitada nao pode travar a venda).
-- A unicidade "no maximo uma NF-e ativa por venda" passa a ser garantida na camada de servico
-- (NotaFiscalEletronicaRepository.existsByVendaIdAndSituacaoNotIn); MySQL nao tem indice unico parcial.
-- O indice nao unico mantem a busca por venda.
ALTER TABLE nota_fiscal_eletronica
    DROP INDEX uk_nota_fiscal_venda,
    ADD KEY idx_nota_fiscal_venda (venda_id);

-- Aviso nao bloqueante da SEFAZ (ex.: cancelamento homologado fora do prazo, cStat 155).
ALTER TABLE nota_fiscal_eletronica
    ADD COLUMN aviso_sefaz VARCHAR(500) NULL AFTER mensagem_sefaz;
