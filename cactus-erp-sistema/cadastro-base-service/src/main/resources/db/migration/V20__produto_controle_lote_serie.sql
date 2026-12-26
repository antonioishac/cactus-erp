-- Controle obrigatorio de lote/validade/serie por produto (EST-08).
ALTER TABLE produto
    ADD COLUMN controla_lote     BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN controla_validade BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN controla_serie    BOOLEAN NOT NULL DEFAULT FALSE;
