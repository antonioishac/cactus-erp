alter table saga_execucao add column empresa_id bigint null;
update saga_execucao s join nota_fiscal_eletronica p on p.venda_id = s.referencia_id set s.empresa_id = p.empresa_id where s.referencia_tipo = 'VENDA';
