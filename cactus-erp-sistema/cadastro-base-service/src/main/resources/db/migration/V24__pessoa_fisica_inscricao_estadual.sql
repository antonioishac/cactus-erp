-- Produtor rural pessoa física é contribuinte de ICMS e tem IE; sem a coluna o valor informado era descartado.
ALTER TABLE pessoa_fisica ADD COLUMN inscricao_estadual VARCHAR(20) NULL;
