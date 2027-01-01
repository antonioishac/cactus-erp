-- Títulos gerados com fração de centavo (ex.: 13,991) ficavam "parciais" depois de recebidos. Só mexe nos em aberto.
UPDATE conta_receber SET valor_original = ROUND(valor_original, 2), valor_saldo = ROUND(valor_saldo, 2)
 WHERE situacao IN ('ABERTA', 'PARCIAL') AND (valor_original <> ROUND(valor_original, 2) OR valor_saldo <> ROUND(valor_saldo, 2));
UPDATE conta_receber SET situacao = 'PAGA' WHERE situacao = 'PARCIAL' AND valor_saldo = 0;
UPDATE conta_pagar SET valor_original = ROUND(valor_original, 2), valor_saldo = ROUND(valor_saldo, 2)
 WHERE situacao IN ('ABERTA', 'PARCIAL') AND (valor_original <> ROUND(valor_original, 2) OR valor_saldo <> ROUND(valor_saldo, 2));
UPDATE conta_pagar SET situacao = 'PAGA' WHERE situacao = 'PARCIAL' AND valor_saldo = 0;
