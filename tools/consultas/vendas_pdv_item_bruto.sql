-- Vendas do PDV gravadas no ERP com o item pelo valor BRUTO (sem desconto/acréscimo), defeito do PDV
-- anterior ao commit 209c4887. SOMENTE LEITURA (um único SELECT). Banco: cactus_vendas (MySQL 8).
--
-- Como rodar (usuário do próprio vendas-service; o -p pede a senha):
--   mysql -h localhost -u cactus_vendas_app -p cactus_vendas < tools/consultas/vendas_pdv_item_bruto.sql
--
-- Critério: item não cancelado cujo valor_total é igual a quantidade x valor_unitario (±0,01) embora
-- desconto e acréscimo não se anulem. diferenca = gravada - esperada (positiva: comissão paga a mais;
-- negativa: a menos, caso de acréscimo/taxa de serviço). Vendas sem comissão também aparecem, com 0.
--
-- Limitações:
--  * Comissão esperada = gravada x líquido / bruto (mantém a taxa aplicada na época, não a configuração atual).
--    Comissão de valor fixo por unidade (objetivo do produto) é reconhecida pela configuração ATUAL; se o
--    objetivo mudou depois da venda, ela é tratada como percentual.
--  * Itens sem comissão por item (vendas antigas): o total da venda é rateado pelo valor dos itens.
--  * Devoluções reduzem a diferença na proporção da quantidade devolvida; vendas canceladas ficam de fora.
--  * Diferença de desconto menor ou igual a 0,01 não é detectável.
--  * Não informa se a comissão já foi paga. Outros relatórios que somam venda_pdv_item.valor_total
--    também ficaram inflados nessas vendas; o valor_final da venda não.
WITH item AS (
    SELECT i.venda_pdv_id,
           i.numero_item,
           COALESCE(i.vendedor_id, v.vendedor_id) AS vendedor_id,
           i.produto_id,
           i.quantidade,
           i.quantidade_devolvida,
           i.valor_total AS bruto,
           ROUND(i.quantidade * i.valor_unitario - i.valor_desconto + i.valor_acrescimo, 2) AS liquido,
           ABS(i.valor_total - i.quantidade * i.valor_unitario) <= 0.0100
               AND ABS(i.valor_desconto - i.valor_acrescimo) > 0.0100 AS afetado,
           i.valor_comissao AS comissao_do_item,
           -- soma à parte: dentro do COALESCE o MySQL 8.0.22 devolve 0 na primeira linha
           SUM(i.valor_total) OVER (PARTITION BY i.venda_pdv_id) AS total_itens,
           COALESCE(v.valor_comissao, 0) AS comissao_venda
    FROM venda_pdv v
    JOIN venda_pdv_item i ON i.venda_pdv_id = v.id AND i.cancelado = 0
    WHERE v.situacao = 'FECHADA'
),
base AS (
    SELECT item.*,
           COALESCE(comissao_do_item, comissao_venda * bruto / NULLIF(total_itens, 0), 0) AS comissao_item
    FROM item
),
ajuste AS (
    SELECT t.*,
           CASE
               WHEN NOT t.afetado OR t.bruto = 0 THEN 0
               WHEN o.taxa_pagamento IS NULL AND o.valor_pagamento IS NOT NULL
                    AND ABS(t.comissao_item - o.valor_pagamento * t.quantidade) <= 0.0001 THEN 0
               ELSE t.comissao_item * (1 - t.liquido / t.bruto)
                    * (1 - t.quantidade_devolvida / NULLIF(t.quantidade, 0))
           END AS excesso
    FROM base t
    LEFT JOIN vendedor vd ON vd.id = t.vendedor_id
    LEFT JOIN comissao_objetivo o
           ON o.comissao_perfil_id = vd.comissao_perfil_id AND o.produto_id = t.produto_id
)
SELECT v.id AS venda_pdv_id,
       v.empresa_id,
       v.id_origem,
       v.data_hora_venda AS data_hora_venda_utc,
       GROUP_CONCAT(DISTINCT a.vendedor_id ORDER BY a.vendedor_id) AS vendedores,
       GROUP_CONCAT(CASE WHEN a.afetado THEN a.numero_item END ORDER BY a.numero_item) AS itens_afetados,
       SUM(IF(a.afetado, a.bruto, 0)) AS valor_itens_gravado,
       SUM(IF(a.afetado, a.liquido, 0)) AS valor_itens_correto,
       MAX(a.comissao_venda) AS comissao_gravada,
       ROUND(MAX(a.comissao_venda) - SUM(a.excesso), 6) AS comissao_esperada,
       ROUND(SUM(a.excesso), 6) AS diferenca
FROM ajuste a
JOIN venda_pdv v ON v.id = a.venda_pdv_id
GROUP BY v.id, v.empresa_id, v.id_origem, v.data_hora_venda
HAVING SUM(a.afetado) > 0
ORDER BY v.empresa_id, v.data_hora_venda, v.id;
