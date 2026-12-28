-- BI-05: canal LOJA também no cubo por dimensão.
ALTER TABLE faturamento_dimensao_diario MODIFY canal VARCHAR(10) NOT NULL COMMENT 'B2B | PDV | LOJA';
