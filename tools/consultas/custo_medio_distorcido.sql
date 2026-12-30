-- Saldos cujo custo médio foi distorcido pelo cancelamento de venda que estornava o estoque usando o PREÇO DE
-- VENDA como custo (defeito corrigido no commit c0dd850b). SOMENTE LEITURA (um único SELECT).
-- Banco: cactus_estoque (MySQL 8).
--
-- Como rodar (usuário do próprio controle-estoque-service; o -p pede a senha):
--   mysql -h localhost -u cactus_estoque_app -p cactus_estoque < tools/consultas/custo_medio_distorcido.sql
--
-- Como calcula: refaz o custo médio de cada produto/depósito, movimento a movimento (ordem do id), com a regra
-- do EstoqueMovimentoService: só ENTRADA e TRANSFERENCIA_ENTRADA mudam o médio; os estornos de venda, de OS e a
-- devolução por NF-e voltam pelo próprio médio (não mudam nada). Entram na lista, se o custo atual diferir do
-- recalculado em mais de 0,01:
--   ESTORNO_VENDA  o saldo recebeu estorno com custo diferente do médio da época;
--   TRANSFERENCIA  (listado mesmo sem diferença calculável) recebeu transferência de um saldo acima. Neste caso
--                  custo_esperado não é confiável: a transferência trouxe o médio já errado e a consulta não o corrige.
--
-- Colunas: diferenca = atual - esperado; impacto_em_valor = diferenca x quantidade atual.
--
-- Limitações:
--  * historico_completo = 'NAO': a quantidade do saldo não bate com o último movimento (carga direta, histórico
--    apagado); o esperado desse saldo não é confiável.
--  * Propagação: só a transferência direta (um salto) é sinalizada. Consignação, transformação, produção
--    (custo do acabado calculado a partir de insumo distorcido) e cadeias de transferências não são corrigidas.
--  * Ajuste manual de entrada sem custo informado grava o médio vigente; se ele já estava distorcido, o valor
--    gravado é reaplicado como se tivesse sido informado.
--  * Só o saldo atual é recalculado. O custo gravado nos movimentos posteriores (saídas, perdas, inventário),
--    curva ABC, CMV/margem e contabilização feitos com o médio errado continuam como estão.
--  * Empresa com custeio FIFO: a camada criada pelo estorno também levou o preço de venda (camada_fifo), e esta
--    consulta não a analisa.
--  * Baixas antigas gravaram o preço de venda como custo_unitario da própria SAIDA: não altera o médio, mas
--    infla relatórios que valorizam saídas pelo movimento.
--  * Saldo depois zerado e reabastecido volta ao custo certo sozinho e não aparece.
WITH RECURSIVE
alvo AS (
    SELECT produto_id, deposito_id
    FROM estoque_movimento
    WHERE origem_tipo = 'ESTORNO_VENDA' AND tipo_movimento = 'ENTRADA'
    UNION
    SELECT m.produto_id, m.deposito_id
    FROM estoque_movimento m
    WHERE m.origem_tipo = 'TRANSFERENCIA' AND m.tipo_movimento = 'TRANSFERENCIA_ENTRADA'
      AND m.produto_id IN (SELECT produto_id FROM estoque_movimento
                           WHERE origem_tipo = 'ESTORNO_VENDA' AND tipo_movimento = 'ENTRADA')
),
mov AS (
    SELECT m.id, m.produto_id, m.deposito_id, m.tipo_movimento, m.origem_tipo, m.origem_id, m.quantidade,
           m.quantidade_anterior, m.quantidade_nova, m.custo_unitario, m.data_movimento,
           ROW_NUMBER() OVER (PARTITION BY m.produto_id, m.deposito_id ORDER BY m.id) AS rn,
           m.tipo_movimento IN ('ENTRADA', 'TRANSFERENCIA_ENTRADA') AND m.custo_unitario IS NOT NULL
               AND m.origem_tipo NOT IN ('ESTORNO_VENDA', 'ESTORNO_VENDA_ONLINE', 'ESTORNO_ORDEM_SERVICO',
                                         'DEVOLUCAO_NFE') AS muda_medio
    FROM alvo a
    JOIN estoque_movimento m ON m.produto_id = a.produto_id AND m.deposito_id = a.deposito_id
),
replay AS (
    SELECT produto_id, deposito_id, rn,
           CAST(IF(muda_medio, custo_unitario, 0) AS DECIMAL(18,6)) AS medio,
           origem_tipo = 'ESTORNO_VENDA' AND tipo_movimento = 'ENTRADA'
               AND ABS(COALESCE(custo_unitario, 0)) > 0.01 AS estorno_distorcido,
           IF(origem_tipo = 'ESTORNO_VENDA', data_movimento, NULL) AS primeiro_estorno
    FROM mov
    WHERE rn = 1
    UNION ALL
    SELECT m.produto_id, m.deposito_id, m.rn,
           CAST(CASE
                    WHEN NOT m.muda_medio THEN r.medio
                    WHEN m.quantidade_anterior <= 0 THEN m.custo_unitario
                    ELSE ROUND((m.quantidade_anterior * r.medio + m.quantidade * m.custo_unitario)
                               / m.quantidade_nova, 6)
                END AS DECIMAL(18,6)),
           r.estorno_distorcido
               OR (m.origem_tipo = 'ESTORNO_VENDA' AND m.tipo_movimento = 'ENTRADA'
                   AND m.custo_unitario IS NOT NULL AND ABS(m.custo_unitario - r.medio) > 0.01),
           COALESCE(r.primeiro_estorno, IF(m.origem_tipo = 'ESTORNO_VENDA', m.data_movimento, NULL))
    FROM replay r
    JOIN mov m ON m.produto_id = r.produto_id AND m.deposito_id = r.deposito_id AND m.rn = r.rn + 1
),
final AS (
    SELECT r.produto_id, r.deposito_id, r.medio AS esperado, r.estorno_distorcido, r.primeiro_estorno,
           u.quantidade_nova AS ultima_quantidade
    FROM replay r
    JOIN mov u ON u.produto_id = r.produto_id AND u.deposito_id = r.deposito_id AND u.rn = r.rn
    WHERE NOT EXISTS (SELECT 1 FROM mov p
                      WHERE p.produto_id = r.produto_id AND p.deposito_id = r.deposito_id AND p.rn = r.rn + 1)
),
direto AS (
    SELECT f.produto_id, f.deposito_id
    FROM final f
    JOIN saldo_estoque s ON s.produto_id = f.produto_id AND s.deposito_id = f.deposito_id
    WHERE f.estorno_distorcido AND ABS(s.custo_medio_ponderado - f.esperado) > 0.01
),
propagado AS (
    SELECT DISTINCT m.produto_id, m.deposito_id
    FROM mov m
    JOIN transferencia_estoque t ON t.id = m.origem_id
    JOIN direto d ON d.produto_id = m.produto_id AND d.deposito_id = t.deposito_origem_id
    JOIN final o ON o.produto_id = d.produto_id AND o.deposito_id = d.deposito_id
    WHERE m.origem_tipo = 'TRANSFERENCIA' AND m.tipo_movimento = 'TRANSFERENCIA_ENTRADA'
      AND m.data_movimento >= o.primeiro_estorno
)
SELECT /*+ SET_VAR(cte_max_recursion_depth = 1000000) */
       dp.empresa_id,
       f.deposito_id,
       dp.nome AS deposito,
       f.produto_id,
       IF(d.produto_id IS NULL, 'TRANSFERENCIA', 'ESTORNO_VENDA') AS causa,
       s.quantidade,
       s.custo_medio_ponderado AS custo_atual,
       f.esperado AS custo_esperado,
       s.custo_medio_ponderado - f.esperado AS diferenca,
       ROUND((s.custo_medio_ponderado - f.esperado) * s.quantidade, 2) AS impacto_em_valor,
       IF(s.quantidade = f.ultima_quantidade, 'SIM', 'NAO') AS historico_completo
FROM final f
JOIN saldo_estoque s ON s.produto_id = f.produto_id AND s.deposito_id = f.deposito_id
JOIN deposito dp ON dp.id = f.deposito_id
LEFT JOIN direto d ON d.produto_id = f.produto_id AND d.deposito_id = f.deposito_id
LEFT JOIN propagado p ON p.produto_id = f.produto_id AND p.deposito_id = f.deposito_id
WHERE d.produto_id IS NOT NULL OR p.produto_id IS NOT NULL
ORDER BY dp.empresa_id, f.deposito_id, f.produto_id;
