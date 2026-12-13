-- Garante no banco "no máximo uma NF-e ativa por venda". A V12 tirou o índice único de venda_id (para permitir nova
-- nota depois de cancelada/rejeitada) e passou a checar só no serviço — check-then-act sem lock, que duas chamadas
-- simultâneas de gerarDeVenda furavam (duas NF-e e dois números queimados). MySQL não tem índice único parcial;
-- a coluna gerada fica NULL quando a nota libera a venda (CANCELADA/REJEITADA) e o índice único ignora NULLs.
-- Se houver duplicidade ativa já gravada, a migration falha de propósito: regularize antes (cancele a duplicada).
ALTER TABLE nota_fiscal_eletronica
    ADD COLUMN venda_ativa_id BIGINT
        GENERATED ALWAYS AS (IF(situacao IN ('CANCELADA', 'REJEITADA'), NULL, venda_id)) STORED
        COMMENT 'Só para o índice único: venda_id enquanto a nota está ativa, NULL quando cancelada/rejeitada',
    ADD UNIQUE KEY uk_nota_fiscal_venda_ativa (venda_ativa_id);
