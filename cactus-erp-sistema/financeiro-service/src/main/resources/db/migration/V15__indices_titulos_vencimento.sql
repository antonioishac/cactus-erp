-- Listagem por empresa ordenada por vencimento; fluxo de caixa e títulos em aberto (situação + vencimento).
CREATE INDEX idx_conta_receber_empresa_venc ON conta_receber (empresa_id, data_vencimento);
CREATE INDEX idx_conta_receber_empresa_sit_venc ON conta_receber (empresa_id, situacao, data_vencimento);
CREATE INDEX idx_conta_pagar_empresa_venc ON conta_pagar (empresa_id, data_vencimento);
CREATE INDEX idx_conta_pagar_empresa_sit_venc ON conta_pagar (empresa_id, situacao, data_vencimento);
