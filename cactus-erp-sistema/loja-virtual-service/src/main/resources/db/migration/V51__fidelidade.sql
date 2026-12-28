-- PUSH-6: fidelidade (pontos e selos), cashback e indicação. Tudo desligado por padrão, por loja.
CREATE TABLE fidelidade_programa (
    loja_id BIGINT NOT NULL,
    pontos_ativo BOOLEAN NOT NULL DEFAULT FALSE, pontos_por_real DECIMAL(10,4) NOT NULL DEFAULT 1,
    valor_ponto DECIMAL(10,4) NOT NULL DEFAULT 0.05, resgate_minimo INT NOT NULL DEFAULT 100,
    selos_ativo BOOLEAN NOT NULL DEFAULT FALSE, selos_necessarios INT NOT NULL DEFAULT 10,
    selo_pedido_minimo DECIMAL(12,2) NOT NULL DEFAULT 0, selo_premio DECIMAL(12,2) NOT NULL DEFAULT 0,
    cashback_ativo BOOLEAN NOT NULL DEFAULT FALSE, cashback_percentual DECIMAL(5,2) NOT NULL DEFAULT 0,
    indicacao_ativo BOOLEAN NOT NULL DEFAULT FALSE, indicacao_bonus_indicador DECIMAL(12,2) NOT NULL DEFAULT 0,
    indicacao_bonus_indicado DECIMAL(12,2) NOT NULL DEFAULT 0, indicacao_pedido_minimo DECIMAL(12,2) NOT NULL DEFAULT 0,
    indicacao_maximo INT NOT NULL DEFAULT 20, uso_maximo_percentual INT NOT NULL DEFAULT 100,
    PRIMARY KEY (loja_id),
    CONSTRAINT fk_fidelidade_programa_loja FOREIGN KEY (loja_id) REFERENCES loja (id) ON DELETE CASCADE
);
CREATE TABLE fidelidade_conta (
    cliente_loja_id BIGINT NOT NULL, loja_id BIGINT NOT NULL,
    pontos BIGINT NOT NULL DEFAULT 0, selos INT NOT NULL DEFAULT 0, credito DECIMAL(12,2) NOT NULL DEFAULT 0,
    codigo_indicacao VARCHAR(12) NULL, indicado_por BIGINT NULL, indicacao_paga BOOLEAN NOT NULL DEFAULT FALSE,
    PRIMARY KEY (cliente_loja_id),
    UNIQUE KEY uk_fidelidade_codigo (loja_id, codigo_indicacao),
    KEY ix_fidelidade_indicado_por (indicado_por),
    CONSTRAINT fk_fidelidade_conta_cliente FOREIGN KEY (cliente_loja_id) REFERENCES cliente_loja (id) ON DELETE CASCADE
);
-- Extrato imutável: só recebe INSERT; correção é um novo lançamento.
CREATE TABLE fidelidade_lancamento (
    id BIGINT NOT NULL AUTO_INCREMENT, cliente_loja_id BIGINT NOT NULL,
    carteira VARCHAR(8) NOT NULL, valor DECIMAL(12,2) NOT NULL, origem VARCHAR(12) NOT NULL,
    pedido_id BIGINT NULL, chave VARCHAR(80) NOT NULL, descricao VARCHAR(150) NOT NULL, criado_em DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_fidelidade_lancamento (cliente_loja_id, chave),
    KEY ix_fidelidade_lancamento_pedido (pedido_id),
    CONSTRAINT fk_fidelidade_lancamento_conta FOREIGN KEY (cliente_loja_id) REFERENCES fidelidade_conta (cliente_loja_id) ON DELETE CASCADE
);
ALTER TABLE pedido ADD COLUMN saldo_usado DECIMAL(18,6) NULL;
