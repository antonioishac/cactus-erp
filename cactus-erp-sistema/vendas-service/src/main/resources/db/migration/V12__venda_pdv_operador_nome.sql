-- BI-05: login do operador enviado pelo PDV, para o ranking de vendedores incluir o balcão.
ALTER TABLE venda_pdv ADD COLUMN pdv_operador_nome VARCHAR(60) NULL AFTER pdv_operador_id;
