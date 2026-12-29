-- Retentativa de e-mail com espera crescente (antes: 5 tentativas em ~2 minutos).
ALTER TABLE notificacao_loja ADD COLUMN proxima_tentativa DATETIME(6) NULL AFTER tentativas;
