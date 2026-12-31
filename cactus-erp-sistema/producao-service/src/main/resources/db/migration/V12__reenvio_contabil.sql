-- Contabilização pendente de reenvio: marcada na transação que conclui ou estorna o apontamento.
ALTER TABLE apontamento
    ADD COLUMN contabil_proxima DATETIME(6) NULL,
    ADD COLUMN contabil_tentativas INT NOT NULL DEFAULT 0,
    ADD KEY idx_apontamento_contabil_proxima (contabil_proxima);

-- o que se perdeu antes (contabilidade fora do ar) volta para a fila; o receptor é idempotente
UPDATE apontamento SET contabil_proxima = UTC_TIMESTAMP(6)
 WHERE aviso_contabil LIKE '%indisponível ou recusou%';
