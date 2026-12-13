-- Cubo de faturamento por dimensão (VENDEDOR | PRODUTO | FORMA_PAGAMENTO) × dia × empresa × canal,
-- agregado pelo ETL a partir de cactus_vendas. Nome denormalizado na gravação (mesmo princípio das
-- dimensões do BI: leitura não depende de outro serviço). Reprocessável por janela de datas.
-- VENDEDOR: só B2B (venda de balcão do PDV não tem vendedor). FORMA_PAGAMENTO: B2B = condição de
-- pagamento da venda; PDV = pagamentos não estornados da venda. PRODUTO: itens não cancelados,
-- líquidos de devolução no PDV.
CREATE TABLE faturamento_dimensao_diario (
    id                 BIGINT        NOT NULL AUTO_INCREMENT,
    data_referencia    DATE          NOT NULL COMMENT 'Dia da venda (PDV: dia LOCAL da loja)',
    empresa_id         BIGINT        NOT NULL,
    canal              VARCHAR(3)    NOT NULL COMMENT 'B2B | PDV',
    dimensao           VARCHAR(20)   NOT NULL COMMENT 'VENDEDOR | PRODUTO | FORMA_PAGAMENTO',
    chave              VARCHAR(40)   NOT NULL COMMENT 'id do vendedor/produto; forma: FP-<id> | TPAG-<codigo NFC-e> | COND-<id>',
    nome               VARCHAR(150)  NULL COMMENT 'Denormalizado na gravação',
    quantidade_vendas  INT           NOT NULL COMMENT 'Vendas (VENDEDOR/PRODUTO) ou pagamentos (FORMA_PAGAMENTO)',
    quantidade_itens   DECIMAL(18,6) NOT NULL DEFAULT 0 COMMENT 'Unidades vendidas — só PRODUTO',
    valor              DECIMAL(18,6) NOT NULL COMMENT 'Faturamento líquido da dimensão no dia',
    data_criacao       DATETIME(6)   NOT NULL,
    data_atualizacao   DATETIME(6)   NOT NULL,
    criado_por         VARCHAR(100)  NULL,
    atualizado_por     VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_fat_dimensao_diario (dimensao, data_referencia, empresa_id, canal, chave),
    KEY idx_fat_dimensao_empresa (dimensao, empresa_id, data_referencia),
    KEY idx_fat_dimensao_data (data_referencia)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
