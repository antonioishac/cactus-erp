-- Encerramento/reabertura chamam estoque e financeiro fora de transação; a marca impede operações concorrentes.
ALTER TABLE os_abertura ADD COLUMN operacao_iniciada_em DATETIME(6) NULL;
