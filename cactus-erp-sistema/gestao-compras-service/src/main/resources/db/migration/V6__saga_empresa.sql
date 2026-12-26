alter table saga_execucao add column empresa_id bigint null;
update saga_execucao s join importacao_nfe p on p.id = s.referencia_id set s.empresa_id = p.empresa_id where s.referencia_tipo = 'IMPORTACAO_NFE';
update saga_execucao s join recebimento_compra r on r.id = s.referencia_id join pedido_compra p on p.id = r.pedido_id set s.empresa_id = p.empresa_id where s.referencia_tipo = 'RECEBIMENTO_COMPRA';
