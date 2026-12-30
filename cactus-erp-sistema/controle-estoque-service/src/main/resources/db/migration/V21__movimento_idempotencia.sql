-- Chave do efeito de estoque atualmente aplicado: repetir o lançamento não baixa de novo.
CREATE TABLE movimento_idempotencia (
    chave VARCHAR(80) NOT NULL PRIMARY KEY,
    criado_em TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
);
