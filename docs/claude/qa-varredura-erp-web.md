# QA: varredura funcional do ERP web (2026-12-20)

Método: Playwright (Edge headless), admin temporário `navegacao.cactus`, backends locais no ar
(seguranca, cadastro-base, estoque, compras, documentos, bi, sincronizacao, vendas, fiscal, os, crm, loja-virtual,
financeiro, contabilidade). Percorridas as 121 rotas do `NavConfig` (+ `/` e `/mobile`) capturando console, rede (4xx/5xx,
falhas) e screenshots; depois, criação/edição/exclusão em cadastros simples.

## Resultado por tela
| Área | Telas | Resultado |
|---|---|---|
| Cadastro Base (clientes, fornecedores, transportadoras, colaboradores, empresas, produtos, tabelas de preço, tributação) | 10 | Carregam sem erro. Transportadora: formulário PF/PJ ok; validação de e-mail inline ok. |
| Estoque (depósitos, saldos, movimentos, transferências, inventários, lotes, séries, kits, ficha, reposição, curva ABC, config) | 12 | OK. Depósito: criar/editar OK (409 em código duplicado, mensagem genérica "Falha ao salvar depósito."). Saldos/Movimentos: 404 em `produtos/2,3,99` (dados órfãos), UI degrada para "#99". |
| Compras | 4 | OK. 404 `colaboradores/1` em Requisições (solicitante órfão), UI não quebra. |
| Vendas | 9 | OK. Condição de pagamento: criar OK (201). |
| CRM, OS, Fiscal, GED, BI | 24 | Sem erros de console/rede. Estágios do funil e Pastas: criar/editar/excluir OK. |
| Financeiro | 18 | OK. Naturezas: criar/editar/inativar OK. Tipos de documento: criar OK. |
| Contabilidade | 6 | OK. Centro de custo: criar OK. |
| Sincronização | 6 | OK. |
| Loja virtual (fora do escopo desta varredura) | 10 | Atributos/Produtos com spinner >12s no momento da captura (outro agente cuida). |
| Segurança | 4 | OK. |
| Agentes (Central) | 1 | **Não testável**: `agentes-service` não sobe local (usuário MySQL `cactus_agentes_app` inexistente). |
| Mobile / alertas (8095) | 1 | **Não testável**: `mobile-bff-service` também sem usuário de banco; o app dispara `POST /alertas/sincronizar` e falha em silêncio (só console). |

## Achados
1. Corrigido: aviso de depreciação antd `Tag bordered={false}` em `PainelSincronizacaoPage` (agora `variant="filled"`). Resta o mesmo aviso em `features/dashboard/*` (domínio de outro agente).
2. Dados órfãos no banco de demonstração (produtos 2/3/99, colaborador 1) geram 404 nas telas; a UI trata, mas vale limpar a massa.
3. Depósitos: conflito 409 mostra mensagem genérica; ideal exibir a mensagem do servidor (baixo impacto).
4. Cobertura de endpoints sem tela: comparando controllers com os usos no front, só `GET /produtos/sem-imagem`, os controllers de agentes (propostas/execuções/perguntar) e banners (loja) não têm uso literal.
5. Limitações: a captura por `pushState` atribui parte das requisições à tela seguinte, e o preenchimento automático não cobre formulários complexos (cliente, produto, pedido, NF-e): esses só foram verificados no carregamento.

Dados de teste criados na base local têm prefixo "QA teste".
