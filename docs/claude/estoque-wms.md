# ANÁLISE: CONTROLE DE ESTOQUE COMPETITIVO (2026-12-24)

Levantado no código (`controle-estoque-service`, `gestao-compras-service`, sincronização).

## 1. O que existe

- Depósitos (principal, filial, CD, trânsito) e saldo por produto x depósito.
- Movimentos imutáveis com origem (compra, venda, PDV, ajuste, transferência, inventário, devolução, kit, loja), saldo insuficiente bloqueado (exceto venda do PDV, que fica negativa e marcada).
- Custo médio ponderado ou FIFO por empresa; aprovação de ajuste por limite.
- Lote com saldo e vencimento próximo; número de série.
- Transferência (enviar/receber) e inventário (cego ou por saldo).
- Recebimento de pedido de compra com conversão de unidade, entrada no estoque e contas a pagar (saga com compensação).
- Sync: o PDV puxa produtos e saldos; vendas do PDV baixam o estoque.
- Relatórios: saldo, ficha de movimentação, curva ABC; insights de reposição, parado e negativo.

## 2. Lacunas verificadas

| Lacuna | Situação atual |
|---|---|
| Entrada por XML da NF-e do fornecedor | **Não existe.** O DF-e baixa o XML, mas nada o transforma em entrada |
| De-para produto do fornecedor (cProd, GTIN, unidade, fator) | Não existe |
| Endereçamento (rua, prédio, nível, posição) | Não existe; o menor nível é o depósito |
| Reserva de saldo | Coluna `quantidade_reservada` existe e **nunca é gravada** |
| Mínimo/máximo/ponto de pedido | Só mínimo e máximo globais no produto, não por depósito |
| Vários códigos de barras por produto/embalagem | Um único `gtin` no produto |
| Controle obrigatório de lote/validade/série por produto | Não há marcação; é opcional em cada movimento; sem FEFO automático |
| Conferência (entrada e expedição) com leitor | Não existe |
| Coletor/mobile de estoque, etiquetas de produto e de endereço | Não existe |
| Bloqueio/quarentena/avaria por saldo | Não existe |

## 3. Como os grandes se comportam

SAP (MM/EWM), TOTVS (SIGAEST/WMS), Oracle NetSuite, Sankhya e Odoo seguem o fluxo: **XML/pedido → conferência → entrada → endereçamento (put-away) → reserva → separação → conferência → expedição**, com inventário cíclico por curva ABC, FEFO, estoque disponível = físico − reservado − bloqueado e sugestão de compra automática.

## 4. Padrões adotados (mudar se o usuário quiser)

- Importação do XML **nunca grava sozinha**: monta a prévia, o usuário confirma os itens sem vínculo, e só então entra o estoque, o custo, o contas a pagar e a ligação com o pedido. O de-para é lembrado; itens já vinculados vêm prontos.
- Chave de acesso única: a mesma nota não entra duas vezes. Nota cancelada é recusada.
- Custo de entrada = valor do item + frete + seguro + outras + IPI/ST não recuperáveis − desconto (rateio por valor); créditos tributários por regime ficam para confirmação do contador.
- Endereçamento é opcional por depósito; sem ele tudo funciona como hoje.

## 5. Backlog

### E1 — Entrada por XML (prioridade)
- **EST-01** Importar XML (upload e a partir do DF-e): validação, fornecedor por CNPJ (cadastro assistido), prévia.
- **EST-02** De-para fornecedor x produto (cProd/GTIN, unidade, fator), com criação assistida do produto (NCM, CEST, GTIN).
- **EST-03** Confirmar: entrada no estoque com custo rateado, lote/validade do XML (rastro), contas a pagar pelas duplicatas, vínculo com pedido e divergências (quantidade/preço), atualização de custo e preço de compra, manifestação opcional. Saga com estorno.
- **EST-04** Telas: importar, conferir, divergências, histórico.

### E2 — Disponibilidade e reposição
- **EST-05** Reserva real (vendas, loja, produção): disponível = físico − reservado.
- **EST-06** Mínimo, máximo e ponto de pedido por depósito; sugestão de compra que gera requisição.
- **EST-07** Vários códigos de barras/embalagens por produto, lidos no PDV, compras e inventário (com sync).
- **EST-08** Controle obrigatório de lote/validade/série por produto e baixa FEFO automática.
- **EST-09** Bloqueio, quarentena e avaria.

### E3 — Endereçamento e operação (WMS leve)
- **EST-10** Endereços por depósito (rua, prédio, nível, posição, tipo, capacidade) e saldo por endereço.
- **EST-11** Put-away sugerido, movimentação entre endereços, localização no PDV e na busca.
- **EST-12** Separação e conferência de pedidos com leitor.
- **EST-13** Inventário cíclico por curva ABC e por endereço.
- **EST-14** Etiquetas de produto, endereço e lote.
- **EST-15** Tela mobile/coletor (PWA): consulta, conferência, contagem, transferência.

### E4 — Gestão
- **EST-16** Indicadores: giro, cobertura, ruptura, acuracidade, perdas; valorização na data.
- **EST-17** Consignação e estoque em poder de terceiros.

## 6. Riscos

- Unidade/fator errado no de-para distorce saldo e custo: mostrar a conversão na conferência.
- Saldo por endereço precisa fechar com o saldo do depósito: escrita só no `EstoqueMovimentoService`.
- Migrar estoque existente para endereços: endereço padrão "GERAL".

## 7. Multi-filial e multi-endereço (complemento)

Hierarquia alvo: **grupo → empresa/filial → depósito → endereço → lote/série**. O mesmo produto pode estar em vários endereços, depósitos e filiais; o saldo de cada nível é a soma do nível abaixo.

Hoje: filial = empresa com depósitos próprios; saldo somado só dentro de uma empresa; a transferência não verifica se os depósitos são de empresas diferentes e não gera documento fiscal; não há endereço.

- **EST-18** Visão consolidada: saldo de um produto em todas as filiais/depósitos/endereços, respeitando o acesso do usuário a cada empresa; consulta no ERP e no PDV ("tem em outra loja?").
- **EST-19** Transferência entre filiais: solicitação, aprovação, separação, em trânsito, recebimento com conferência e divergência; NF-e de transferência quando houver circulação entre estabelecimentos (CFOP 5152/6152; regras de ICMS/IBS-CBS validadas com o contador).
- **EST-20** Regras por filial: mínimo/máximo, custo, endereço e disponibilidade próprios; reposição sugerida entre filiais antes de comprar.
- **EST-21** Venda ou retirada de outra filial (reserva no depósito de origem).

## 8. Diferencial: estoque inteligente e mobile

**Ideia central: "o dia resolvido no celular".** Em vez de relatórios, uma fila de decisões; cada aviso traz o motivo e um botão de ação. Regra calcula, IA explica e prioriza, a pessoa aprova.

Já existe (M2/M3): reposição, estoque parado, anomalias, central de alertas e push em código (falta HTTPS em servidor e coletor para avisar com o ERP fechado).

- **INO-01** Coletor de alertas no servidor + push com o ERP fechado (pré-requisito).
- **INO-02** Previsão de ruptura: venda média com dia da semana e sazonalidade + prazo do fornecedor = "acaba em 4 dias, peça até quinta".
- **INO-03** Pedido em um toque: sugestão por fornecedor, editar quantidade, gerar requisição/pedido (ou transferir de outra filial).
- **INO-04** Mais vendidos e em alta/queda: hoje, semana, mês, ano; por hora e dia da semana, por filial; quantidade, faturamento e margem.
- **INO-05** Resumo diário do dono: vendas, rupturas, risco de validade, divergências; no app e por push.
- **INO-06** Validade e encalhe: o que vence ou está parado, com sugestão de promoção ou devolução e o valor em risco.
- **INO-07** Lista de estoque baixo no celular, ordenada por lucro perdido por dia, com ações (pedir, transferir, ignorar, ajustar mínimo).
- **INO-08** Tarefas para funcionários: repor gôndola, contar, conferir entrada; atribuição, leitura de código e foto.
- **INO-09** Contagem cíclica sugerida: os itens com maior chance de erro ou perda.
- **INO-10** Perguntar ao estoque em linguagem natural (sobre o "Pergunte ao ERP" do agentes-service), por texto ou voz.
- **INO-11** Entrada por foto da nota ou do QR/código de barras no celular, ligada à importação de XML (chave de acesso).
- **INO-12** Perdas suspeitas: divergência recorrente por produto, turno ou depósito.

Ordem: INO-01, 04, 07, 02, 03, 05; depois o restante. Cuidados: previsão exige histórico (mostrar confiança e não inventar), sem dados pessoais no prompt, limite de custo de IA.

## SUP-08 a SUP-12 (2027-01-01): decisões e armadilhas

- Documento de transferência = `transferencia_estoque.documento_id` (id da primeira linha); uma linha só fica sem documento. As ações do documento rodam numa transação; receber com falta continua item a item.
- Estorno de devolução: financeiro primeiro (é quem pode recusar), estoque depois; os dois passos são idempotentes, então repetir a ação conclui o que faltou.
- Token de serviço do gestao-compras ganhou `CADASTRO_COLABORADOR_CONSULTAR` e `FINANCEIRO_CONSULTAR` (vale depois de reiniciar o seguranca-service).
- Empacotar um serviço que está rodando no Windows deixa o jar sem as dependências (o repackage não consegue renomear). Derrube o serviço antes de `mvn package`.
- Em kit/montagem, `GET /saldos/produto/{p}/deposito/{d}` mostra quantos dá para montar; o saldo físico está em `GET /saldos`.
