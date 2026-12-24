# REGRAS: RELATÓRIOS DE ESTOQUE E APP MOBILE (2026-12-24)

Complementa `estoque-wms.md` e reaproveita `common.report` (ver `relatorios.md`). Já existem: saldo, ficha de movimentação e curva ABC (PDF/XLSX).

## 1. Central de relatórios (regras)

**Uma tela única**: escolhe o relatório, filtra, vê na tela, exporta.

**Filtros (combináveis, só os que fazem sentido em cada relatório)**
- Período: hoje, ontem, semana, mês, ano, personalizado; comparar com período anterior ou mesmo período do ano passado.
- Onde: filial, depósito, endereço (rua, prédio, nível, posição).
- O quê: produto, código de barras, grupo, subgrupo, marca, tipo SPED, fornecedor, lote, série, validade, situação.
- Movimento: tipo, origem, usuário, documento.
- Condição: saldo zerado, negativo, abaixo do mínimo, acima do máximo, parado há N dias, a vencer em N dias, curva ABC/XYZ.
- Venda: canal (PDV, ERP, loja), operador, forma de pagamento, hora, dia da semana.

**Resultado**
- Agrupar por até 3 níveis, ordenar, escolher colunas, subtotais e totais, gráfico, Top N, detalhar até o movimento.
- Visões salvas (pessoais ou da equipe), favoritos, exportar PDF, XLSX e CSV, agendar envio.

**Regras**
- Sempre filtrado pelas empresas/filiais a que o usuário tem acesso.
- Custo, margem e lucro só com permissão própria.
- Paginação no servidor; exportação grande é assíncrona com aviso; limite de período configurável.
- Filtros aplicados aparecem no cabeçalho do arquivo, com data, usuário e filial.
- Valor de estoque em data passada é calculado pelos movimentos, não pelo saldo atual.
- Nenhum número estimado aparece como real: previsão vem marcada com confiança.

**Relatórios**
| Grupo | Relatórios |
|---|---|
| Posição | saldo atual e em data, por filial/depósito/endereço, valorização, reservado x disponível |
| Movimento | ficha, entradas, saídas, ajustes, perdas, transferências, devoluções |
| Reposição | abaixo do mínimo, previsão de ruptura, sugestão de compra, cobertura em dias |
| Giro | mais e menos vendidos, ABC/XYZ, parados, giro, sazonalidade, por hora |
| Controle | inventários e divergências, acuracidade, lote/validade, rastreabilidade, negativos |
| Gestão | margem, ruptura e venda perdida, fornecedores (prazo, divergência), auditoria por usuário |

## 2. App mobile (PWA) — regras

**Perfis:** dono/gerente (decide), estoquista (executa), vendedor (consulta). O menu e os valores seguem a permissão.

**Telas**
1. Início: fila de decisões e resumo do dia.
2. Estoque baixo: ordenado por venda perdida por dia; ações pedir, transferir, ajustar mínimo, adiar.
3. Mais vendidos: hoje, semana, mês, ano, por filial.
4. Consulta: leitor de código de barras; saldo por filial, depósito, endereço e lote; preço.
5. Tarefas: repor, contar, conferir entrada, separar, transferir.
6. Alertas e configurações.

**Regras**
- Poucos toques: toda ação principal em até 3.
- Ação que altera estoque ou gera pedido pede confirmação e registra usuário, hora e aparelho; ajuste acima do limite vai para aprovação.
- Sem internet: consulta usa o último dado com a data visível; contagem e conferência ficam em fila e sincronizam uma única vez; pedido e transferência exigem conexão.
- Conflito (saldo mudou durante a contagem): mostrar e pedir nova contagem, nunca sobrescrever.
- Notificações: estoque crítico, validade, divergência, pedido para aprovar; agrupadas, com horário de silêncio e escolha por tipo; sem valores sensíveis no texto do bloqueio de tela.
- Segurança: sessão com expiração, bloqueio por inatividade, sem dados sensíveis guardados no aparelho.

## 3. Backlog
- **REL-01** Motor de filtros/agrupamento/colunas no servidor, permissão de custo.
- **REL-02** Tela central de relatórios, visões salvas e favoritos.
- **REL-03** Relatórios de posição e movimento.
- **REL-04** Relatórios de reposição e giro.
- **REL-05** Controle e gestão.
- **REL-06** Exportação assíncrona e agendamento.
- **MOB-01** Início e estoque baixo.
- **MOB-02** Mais vendidos e consulta por código.
- **MOB-03** Tarefas, contagem e conferência offline.
- **MOB-04** Notificações e preferências.
