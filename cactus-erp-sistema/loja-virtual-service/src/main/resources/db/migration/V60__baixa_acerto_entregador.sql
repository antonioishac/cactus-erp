-- Acerto com o entregador: baixa do título (tipo BAIXAR) na conta onde o dinheiro entrou.
ALTER TABLE integracao_financeira ADD COLUMN conta_bancaria_id BIGINT NULL;
