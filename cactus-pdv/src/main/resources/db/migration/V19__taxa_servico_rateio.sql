-- Parcela do acrescimo rateado que e taxa de servico (preservada em desconto/acrescimo na venda total)
ALTER TABLE PDV_VENDA_DETALHE
    ADD COLUMN VALOR_TAXA_SERVICO_RATEIO DECIMAL(18,6) NULL;
