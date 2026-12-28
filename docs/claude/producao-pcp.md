# ANÁLISE: MÓDULO DE PRODUÇÃO (PCP) E CUSTOS INDUSTRIAIS (2026-12-24)

Para quem fabrica o que vende: saber o que consome, quanto custa fabricar, por quanto vender e o que sobrou de margem.

## 1. Nichos atendidos

| Nicho | Exemplos | O que pesa |
|---|---|---|
| Alimentos e bebidas | padaria, confeitaria, cozinha industrial, laticínio, embutidos, cervejaria | receita, rendimento, perda de cocção, lote e validade, alergênicos, rótulo, rastreabilidade (ANVISA) |
| Restaurante/bar | pratos e drinks | ficha técnica, baixa automática na venda, CMV |
| Metalmecânica/peças | usinagem, autopeças | estrutura multinível, roteiro, hora-máquina, refugo, terceirização |
| Confecção/calçados | roupas, uniformes | grade, consumo por tamanho, facção |
| Móveis/marcenaria/gráfica | sob encomenda | orçamento por projeto, ordem por pedido |
| Cosméticos/química/limpeza | saneantes | fórmula percentual, lote, densidade, controle de qualidade |

## 2. Como os ERPs grandes tratam

- **SAP (PP + CO-PC):** lista técnica (BOM), roteiro, centros de trabalho, ordem de produção, confirmação, custo padrão x custo real, desvios.
- **TOTVS Protheus (PCP + custos) e Datasul:** estrutura de produto, OP, apontamento, empenho, MRP, Bloco K.
- **Sankhya, Senior, Oracle NetSuite, Odoo Manufacturing:** os mesmos blocos; Odoo tem BOM multinível, ordens de trabalho e custo por operação.
- **Omie, Bling e afins:** em geral ficha técnica/kit e ordem de produção simples.

Padrão comum: **ficha técnica → ordem de produção → consumo e apontamento → custo real → preço → venda**.

## 3. O que o Cactus ERP já tem (verificado no código)

- `TipoItemSped` no cadastro (matéria-prima, embalagem, produto em processo, acabado, subproduto, intermediário).
- Kit simples em `controle-estoque-service` (`/api/v1/kits/{id}/componentes` e `/baixar`): um nível, sem perda, sem unidade, sem custo. A baixa é chamada manual; nenhuma venda (ERP, PDV, loja) a dispara.
- Custo médio ponderado por depósito, atualizado nas entradas; lote/depósitos/inventário.
- `Produto.valorCusto` digitado à mão (não é calculado por composição).
- Centro de custo na contabilidade; agente de preço/margem (usa `valorCusto`).

**Não existe:** ficha técnica de verdade, ordem de produção, apontamento, custo de fabricação, formação de preço, MRP, Bloco K.

## 4. Como o usuário vai responder às perguntas

| Pergunta | Tela/funcionalidade |
|---|---|
| O que entra no produto? | Ficha técnica (multinível, rendimento, perda, versão) |
| O que gastei nesta produção? | Ordem de produção: previsto x consumido |
| Quanto custou cada unidade? | Custo da OP: material + mão de obra + máquina + indiretos + terceiros − subprodutos, dividido pela quantidade boa |
| Por quanto vender? | Formação de preço: custo + impostos + despesas variáveis + margem (markup divisor) |
| Estou ganhando? | Margem por produto, CMV, desvio padrão x real |
| Como vendo? | O acabado entra no estoque com custo e é vendido no PDV, Vendas e Loja como qualquer produto |

**Fórmulas**
- Consumo = quantidade líquida ÷ (1 − perda%).
- Custo unitário = custo total da OP ÷ quantidade boa.
- Preço = custo unitário ÷ (1 − (impostos% + comissão/taxas% + despesas% + lucro%)). Soma ≥ 100% é recusada.

## 5. Arquitetura proposta

- Novo `producao-service` (padrão dos demais: camadas globais, Flyway, `common`, saga para baixa de insumos + entrada do acabado, idempotente).
- Estoque continua dono do saldo: novas origens `PRODUCAO_CONSUMO`, `PRODUCAO_ENTRADA` e estornos; estoque devolve o custo unitário de cada consumo.
- A ficha técnica passa a ser a fonte única; o kit atual vira ficha do tipo "montagem na venda" (migração dos componentes).
- Custo calculado atualiza `Produto.valorCusto`; o preço só muda com confirmação do usuário.
- Entrar no `deploy/` (compose, Caddyfile, Dockerfile.proxy, mysql-init) e no `stack.py`.

## 6. Backlog

### P1 — Ficha técnica e custo (entrega valor sozinha)
- **PRD-01** Esqueleto `producao-service`, permissões `PRODUCAO_CONSULTAR/GERENCIAR`, deploy.
- **PRD-02** Ficha técnica: cabeçalho (produto, rendimento, versão, vigência, tipo: produção ou montagem na venda), itens (insumo, quantidade, unidade com conversão, perda%), subfichas multinível, bloqueio de ciclo.
- **PRD-03** Custo previsto: explosão da ficha com custo médio; simulação "se o insumo subir X%"; histórico.
- **PRD-04** Formação de preço: perfis (impostos, taxas, despesas, lucro), markup divisor, preço sugerido x atual, aplicar no produto.
- **PRD-05** Telas: ficha técnica, árvore de custo, preço. Imprimir/exportar.

### P2 — Ordem de produção e custo real
- **PRD-06** Ordem de produção: manual, por pedido de venda ou por estoque mínimo; estados planejada, liberada, em produção, concluída, cancelada; empenho/reserva.
- **PRD-07** Apontamento: consumo real, quantidade boa, refugo com motivo, parcial; baixa e entrada no estoque (saga); estorno.
- **PRD-08** Lote e validade do acabado; rastreabilidade insumo → acabado → venda (FEFO).
- **PRD-09** Custo real: material + mão de obra (hora) + máquina + rateio de indiretos + terceiros − subprodutos; previsto x real.
- **PRD-10** Telas de chão de fábrica (tablet) e painel das OPs.

### P3 — Venda e integrações
- **PRD-11** Montagem na venda: PDV, Vendas e Loja baixam os insumos pela ficha (restaurante); substitui a baixa manual de kit; inclui adicionais/remoções do item.
- **PRD-12** Sync PDV: produto fabricado com custo, lote e validade.
- **PRD-13** Contabilidade: matéria-prima → produto em processo → acabado → CMV.

### P4 — Indústria
- **PRD-14** Roteiro de operações e centros de trabalho (capacidade, custo/hora), tempo de preparação.
- **PRD-15** MRP: necessidade líquida a partir de pedidos e estoque mínimo, sugerindo OPs e solicitações de compra.
- **PRD-16** Industrialização por terceiros (remessa/retorno, CFOP 5901/5902/5124) — depende do fiscal. Feito (2026-12-28): só o controle de saldo em poder de terceiros; o material continua no estoque da empresa.
- **PRD-17** Controle de qualidade: plano de inspeção, quarentena, reprovação.

### P5 — Fiscal e nicho
- **PRD-18** SPED Bloco K (saldos, produção, consumo, industrialização por terceiros) e registro 0210 quando exigido — validar obrigatoriedade e leiaute vigente com o contador.
- **PRD-19** Alimentos: alergênicos, tabela nutricional e etiqueta (RDC 429/2020 e IN 75/2020), etiqueta com lote/validade.
- **PRD-20** Indicadores no BI: CMV, margem por produto, perdas, rendimento, desvio de custo; relatórios.
- **PRD-21** Agente de IA: alerta de margem abaixo do alvo quando o custo do insumo sobe.

## 7. Padrões adotados (mudar se o usuário quiser)

- Custeio: médio ponderado real (absorção); custo padrão fica como comparação, não como base contábil.
- Indiretos rateados por hora ou por unidade, configurável; sem configuração, custo = material + apontamentos.
- Insumo sem saldo: bloqueia o apontamento, com opção por empresa de permitir negativo (restaurante).
- Ordem de entrega: P1 → P2 → P3 → P4 → P5.

## 8. Riscos

- Unidade de medida e conversão erradas distorcem todo o custo: validar na ficha.
- Insumo sem custo (nunca comprado): sinalizar custo incompleto, nunca tratar como zero em silêncio.
- Baixa na venda duplicada no sync do PDV: idempotência por item de venda.

## 9. Estado da P1 (PRD-01 a 05, 2026-12-24)

- `producao-service` porta 8097, schema `cactus_producao`; API: `/api/v1/fichas` (+ `/nova-versao`, `/situacao`, `/custo`, `/custo/simular`, `/custo/historico`, `/preco`) e `/api/v1/perfis-preco`. No estoque: `GET /api/v1/saldos/custo-medio`.
- Subficha: insumo que tem ficha ativa e vigente é explodido automaticamente (vale a maior versão). Insumo sem ficha usa custo médio do estoque, depois `valorCusto`, depois `valorCompra`; sem nenhum, o custo sai como parcial e não há preço sugerido.
- Conversão automática só em massa, volume e comprimento; CX, PCT etc. exigem fator na ficha.
- Aplicar preço é feito pela tela direto no cadastro (`PATCH /produtos/{id}/preco-venda`), com a permissão do usuário.
- Ficou para depois: gravar o custo em `Produto.valorCusto` (falta endpoint no cadastro) e migrar os kits do estoque para fichas "montagem na venda" (PRD-11).

PRD-11 (2026-12-26): a produção publica a composição em `PUT /api/v1/composicoes-venda` (estoque, V9); o `EstoqueMovimentoService` troca a venda/estorno do produto montado pelos insumos e registra em `montagem_baixa`.

## 10. PRD-06 e PRD-07 (ordem de produção e apontamento, 2026-12-24)

- API `/api/v1/ordens` (+ `/liberar`, `/concluir`, `/cancelar`, `/apontamentos`, `.../reprocessar`, `.../estornar`). Telas em Produção > Ordens de produção.
- Materiais da ordem = itens do primeiro nível da ficha (intermediário com ficha própria é estocado e tem a sua ordem). Empenho é lógico, dentro do PCP: não reserva saldo no estoque.
- Saga: apontamento gravado antes; movimentos idempotentes no estoque (`PRODUCAO_CONSUMO`, `PRODUCAO_ENTRADA`, `ESTORNO_*`). Estoque fora do ar deixa o apontamento pendente (reprocessar); recusa (saldo) devolve o que já saiu.
- Custo real = material consumido ÷ quantidade boa (refugo encarece a unidade). Mão de obra, máquina e indiretos ficam no PRD-09.
- Ficou para depois: gerar OP automaticamente por pedido ou estoque mínimo (há os campos `origem`/`origemId`), permitir saldo negativo por empresa, lote/validade do acabado (PRD-08).

## 11. PRD-13 (contabilização da produção, 2026-12-24)

- Eventos `PRODUCAO_CONSUMO` (processo x matéria-prima) e `PRODUCAO_ENTRADA` (acabado x processo), origemId = apontamento; contas vêm das regras de contabilização da empresa. Sem regra não lança e grava `aviso_contabil` no apontamento; o botão Contabilizar (reprocessar) repete. Estorno do apontamento estorna os dois.
- Exige `CONTABIL_LANCAR` no cliente `producao-service` (reiniciar o seguranca-service) e `CACTUS_CONTABILIDADE_BASE_URL` fora do ambiente local.
- Não feito: CMV na venda (a variável já existe no `deploy/docker-compose.yml`).

## 12. PRD-14 (roteiro e centros de trabalho, 2026-12-26)

- `/api/v1/centros-trabalho` (sem exclusão: inativar). Roteiro vai no corpo da ficha (`operacoes`); execução por receita, preparação uma vez por cálculo/ordem. A ordem copia o roteiro do primeiro nível com o custo/hora do momento.
- Apontamento aceita `horas` por centro (minutos); sem elas, usa o previsto proporcional. O custo entra na entrada do acabado e no custo real.
- Não feito: contabilização da mão de obra/máquina (os eventos levam só material), programação por capacidade.
