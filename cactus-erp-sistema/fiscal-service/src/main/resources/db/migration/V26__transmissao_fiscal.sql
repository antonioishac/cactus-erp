-- Reserva de transmissão: as chamadas ao cadastro/SEFAZ/ACBr saíram da transação do banco; o token impede que o mesmo
-- documento seja enviado duas vezes e a data permite retomar (após queda) a reserva vencida.
ALTER TABLE nota_fiscal_eletronica
    ADD COLUMN transmissao_token CHAR(36) NULL,
    ADD COLUMN transmissao_em DATETIME(6) NULL;
ALTER TABLE nota_fiscal_consumidor
    ADD COLUMN transmissao_token CHAR(36) NULL,
    ADD COLUMN transmissao_em DATETIME(6) NULL;
ALTER TABLE nota_fiscal_servico
    ADD COLUMN transmissao_token CHAR(36) NULL,
    ADD COLUMN transmissao_em DATETIME(6) NULL;
ALTER TABLE cte_cabecalho
    ADD COLUMN transmissao_token CHAR(36) NULL,
    ADD COLUMN transmissao_em DATETIME(6) NULL;
ALTER TABLE mdfe_cabecalho
    ADD COLUMN transmissao_token CHAR(36) NULL,
    ADD COLUMN transmissao_em DATETIME(6) NULL;
