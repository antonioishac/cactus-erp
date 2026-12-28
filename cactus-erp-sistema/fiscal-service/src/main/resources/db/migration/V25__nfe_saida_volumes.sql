alter table nota_fiscal_eletronica
    add column data_saida datetime(6) null,
    add column volumes_quantidade int null,
    add column volumes_especie varchar(60) null,
    add column peso_liquido decimal(15,3) null,
    add column peso_bruto decimal(15,3) null;
