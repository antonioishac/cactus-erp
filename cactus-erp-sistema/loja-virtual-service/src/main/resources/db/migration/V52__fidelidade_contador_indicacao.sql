-- Limite de indicações conferido de forma atômica na carteira do indicador.
ALTER TABLE fidelidade_conta ADD COLUMN indicacoes_pagas INT NOT NULL DEFAULT 0;
UPDATE fidelidade_conta f
JOIN (SELECT cliente_loja_id, COUNT(*) n FROM fidelidade_lancamento WHERE chave LIKE 'INDICOU:%' GROUP BY cliente_loja_id) l
  ON l.cliente_loja_id = f.cliente_loja_id
SET f.indicacoes_pagas = l.n;
