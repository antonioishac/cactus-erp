-- Relatórios por período filtram sem empresa: o índice (empresa_id, data) não servia e a tabela era varrida inteira.
CREATE INDEX idx_venda_pdv_situacao_data ON venda_pdv (situacao, data_hora_venda);
CREATE INDEX idx_venda_situacao_data ON venda_cabecalho (situacao, data_venda);
CREATE INDEX idx_venda_comissao_data ON venda_comissao (data_lancamento);
