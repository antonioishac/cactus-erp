-- Alíquotas de 2027: CBS = referência de 10,5% (Resolução do Senado 61/2026) menos 0,1 ponto (LC 214/2025 art. 347);
-- IBS 0,05% estadual + 0,05% municipal (art. 344). Ato Conjunto RFB/CGIBS 29/2026. Se lei específica fixar outra
-- alíquota da CBS, atualizar esta linha. Ver docs/claude/parecer-contabil-fiscal.md.
INSERT INTO aliquota_ibs_cbs_vigencia (ano, aliquota_ibs_uf, aliquota_ibs_municipio, aliquota_cbs, fundamento) VALUES
    (2027, 0.0500, 0.0500, 10.4000, 'LC 214/2025 arts. 344 e 347; Res. Senado 61/2026; Ato Conjunto RFB/CGIBS 29/2026');
