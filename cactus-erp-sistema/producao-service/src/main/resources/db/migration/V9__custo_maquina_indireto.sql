-- parcelas do custo/hora (o restante é mão de obra); linhas antigas ficam inteiras como mão de obra
ALTER TABLE centro_trabalho
    ADD COLUMN custo_maquina_hora DECIMAL(18,6) NOT NULL DEFAULT 0,
    ADD COLUMN custo_indireto_hora DECIMAL(18,6) NOT NULL DEFAULT 0;
ALTER TABLE ordem_producao_operacao
    ADD COLUMN custo_maquina_hora DECIMAL(18,6) NOT NULL DEFAULT 0,
    ADD COLUMN custo_indireto_hora DECIMAL(18,6) NOT NULL DEFAULT 0;
ALTER TABLE apontamento_hora
    ADD COLUMN custo_maquina_hora DECIMAL(18,6) NOT NULL DEFAULT 0,
    ADD COLUMN custo_indireto_hora DECIMAL(18,6) NOT NULL DEFAULT 0;
