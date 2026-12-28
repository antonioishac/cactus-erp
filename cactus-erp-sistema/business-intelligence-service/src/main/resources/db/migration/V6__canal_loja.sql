-- BI-02: canal LOJA (loja online/app) não cabe em VARCHAR(3).
ALTER TABLE faturamento_diario MODIFY canal VARCHAR(10) NOT NULL COMMENT 'B2B | PDV | LOJA';
