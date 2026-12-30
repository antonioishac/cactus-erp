-- Nome da oferta (combo / leve X pague Y) que deu o desconto da linha, para o cupom.
ALTER TABLE PDV_VENDA_DETALHE ADD COLUMN NOME_OFERTA VARCHAR(150) NULL;
