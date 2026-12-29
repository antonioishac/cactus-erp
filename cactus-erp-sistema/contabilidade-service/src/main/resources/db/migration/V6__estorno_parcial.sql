-- Estorno parcial (devolução parcial): o valor do evento contabilizado dá a proporção a reverter.
-- Lançamentos antigos ficam NULL e usam a soma dos débitos.
ALTER TABLE lancamento_contabil
    ADD COLUMN valor_evento DECIMAL(18,6) NULL AFTER evento_contabil,
    ADD KEY idx_lancamento_estorno_de (estorno_de_id);
