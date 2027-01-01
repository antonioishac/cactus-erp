# ANÁLISE: E-COMMERCE COMPLETO INTEGRADO AO ERP — o que existe, o que falta, como entregar (2026-12-13)

Pedido do usuário: "um e-commerce disponível para que o cliente tenha seus produtos oferecidos na web, com todos os
benefícios de um e-commerce — pagamentos, entregas — tudo sincronizado com o ERP". O tema já tinha sido descrito
antes: é a **Fase 13 — Loja Virtual B2C white label multi-nicho** (ver `comercial-e-loja-virtual.md`, decisões de
2026-09-04: standalone primeiro, SaaS por assinatura sem split, `Loja` como tenant). Nada na memória de sessão
sobre isso — a fonte é esta documentação. Este arquivo NÃO repete aquelas decisões; completa o que falta.

## 1. Estado real (verificado no código em 2026-12-13)

**Pronto no `loja-virtual-service`** (Fase 13, sub-fases 1-4, validadas ao vivo em setembro/2026): catálogo multi-tenant
(Loja, Categoria em árvore, Atributo dinâmico por categoria, Produto + Variante com SKU/GTIN/preço/estoque próprios),
carrinho público por token (guest checkout), pedido com snapshot e máquina de estados
(`AGUARDANDO_PAGAMENTO → PAGO → EM_SEPARACAO → ENVIADO → ENTREGUE`, `CANCELADO` antes do envio), reserva de estoque,
expiração de carrinho, emissão de NFC-e (Simples) via `fiscal-service`, relatórios de pedidos, admin da plataforma
no `cactus-erp-web` (Lojas/Categorias/Atributos/Produtos/Variantes/Pedidos).

**Correção (2026-12-13, a pedido do usuário "o back estava pronto?")**: o backend NÃO estava pronto para um storefront — todo o
catálogo (`/lojas`, `/categorias-loja`, `/produtos-loja`) exige token de staff (`LOJA_CONSULTAR`); só `/carrinhos/**` era
público. Faltava a leitura pública do catálogo. Entregue em seguida: `GET /api/v1/vitrine/{subdominio}` (loja),
`/categorias`, `/produtos?categoriaId&busca&page&size&sort` e `/produtos/{id}` — só loja ativa com assinatura ativa, só
produto/variante/categoria ativos, sem NCM/CSOSN/GTIN nem quantidades de estoque (só `disponivel`); testado com MySQL real
(`VitrineIntegrationTest`, 10 casos). Ainda faltam para vender de verdade: gateway, frete, notificações (E1-E3).

**Não existe** (confirmado: nenhum código de gateway, frete, notificação, vitrine):
| Lacuna | Consequência hoje |
|---|---|
| **Vitrine pública (storefront)** — o site que o comprador final acessa | **não há e-commerce para o cliente final** — só API + admin interno |
| Gateway de pagamento (PIX, cartão, boleto) | `confirmarPagamento` é ação manual; ninguém consegue pagar online |
| Frete (cálculo, etiqueta, rastreio) | `valorFrete` existe no pedido mas nunca é calculado |
| Notificações (e-mail/WhatsApp/push) | cliente e lojista não são avisados de nada |
| Devolução/reembolso/estorno | pedido enviado não tem caminho de volta |
| Painel do lojista self-service | só a equipe Cactus opera |
| Sincronização com o ERP (modo canal) | loja e ERP são dois mundos |
| Cupom, promoção, avaliações, busca, SEO, carrinho abandonado | sem os "benefícios de e-commerce" |
| Documento fiscal correto para venda online | ver risco R1 |

## 2. Arquitetura recomendada

```
Comprador ──► Storefront (Next.js SSR, multi-tenant por domínio) ──► loja-virtual-service (BFF público + tenant)
                                                                        │ pagamentos │ frete │ notificações (provedores atrás de interfaces)
Lojista ───► Painel do lojista (cactus-erp-web, rotas /loja/*; app via PWA) ─────────┘
                                                                        │
                      MODO CANAL (cliente já tem o ERP): sincronização bidirecional
                      catálogo/preço/estoque ERP ─► loja     pedido pago loja ─► Venda (vendas-service, saga)
                                                              ├─► baixa de estoque (controle-estoque)
                                                              ├─► conta a receber + taxa do gateway (financeiro)
                                                              ├─► documento fiscal (fiscal-service)
                                                              └─► contabilização (hooks já existentes)
```

Princípios:
- **Provedor sempre atrás de interface + simulador determinístico** (mesmo padrão do TEF, `cactus-pdv/TEF.md`):
  `GatewayPagamento`, `ProvedorFrete`, `CanalNotificacao`. Implementação real plugável por loja (credenciais por
  tenant, cifradas), simulador para teste e homologação. Nada de lógica de negócio acoplada a um provedor.
- **Pagamento**: o servidor da Cactus **nunca vê número de cartão** (tokenização/checkout hospedado do provedor →
  escopo PCI mínimo, SAQ-A). Webhook com verificação de assinatura, **idempotente** por id do evento; pedido só vira
  `PAGO` por webhook/consulta ao provedor, nunca por chamada do navegador. PIX com QR dinâmico e expiração.
  Estorno/reembolso total e parcial. Sem split (decisão de 2026-09-04: cada loja usa as próprias credenciais).
- **Frete**: agregador (Melhor Envio/Frenet/Correios) para cotação + etiqueta + rastreio, mais regras próprias
  (frete grátis acima de X, tabela por CEP/região, entrega própria por raio, **retirada na loja física** — liga com o
  PDV). Peso/dimensões por variante (campos novos).
- **Storefront**: **Next.js (SSR/ISR)** — SEO é requisito de e-commerce, e SPA pura perde. Multi-tenant resolvendo a
  loja pelo domínio/subdomínio; tema white label por *design tokens* (cores, logo, tipografia) mais blocos de página
  configuráveis; páginas: home, categoria com filtros por atributo dinâmico, produto com variantes, carrinho,
  checkout, conta do cliente, rastreio. Projeto-irmão `cactus-loja-web` (já previsto na sub-fase 7 original).
  schema.org/Product, sitemap, Open Graph, imagens otimizadas, Core Web Vitals.
- **Busca**: começar com busca no banco (índices FULLTEXT/prefixo) e **facetas por atributo**; migrar para Meilisearch/
  OpenSearch quando o catálogo justificar.
- **Sincronização ERP** — o que dá "tudo sincronizado": estoque **disponível** (saldo − reservas − colchão de
  segurança) publicado por evento; preço e promoção com uma fonte de verdade só; pedido pago entra no ERP por **saga
  orquestrada** (mesmo padrão de vendas/compras já adotado) com compensação; cliente do e-commerce vira cliente único
  no cadastro (CRM). Reaproveita o mecanismo de pull/push da Fase 6 (PDV).

## 3. Riscos e pontos que exigem decisão

- **R1 — Documento fiscal (potencialmente crítico):** a sub-fase 3 emite **NFC-e** para pedido da loja. NFC-e é, em
  regra, para venda **presencial** (e entrega em domicílio dentro da UF, conforme a UF); venda online **interestadual
  exige NF-e (modelo 55)**. É preciso validar com contador/legislação da UF antes de ir à produção e, provavelmente,
  trocar para NF-e 55 (o `fiscal-service` já emite). Tratar como item de backlog de prioridade alta, não como detalhe.
- **R2 — Antifraude/chargeback:** cartão online exige antifraude do provedor e política de contestação.
- **R3 — LGPD:** consentimento, política de privacidade, exclusão/anonimização de cliente, base legal de marketing.
- **R4 — Reforma tributária (IBS/CBS)** vale para a NF-e do e-commerce (já tratada no `fiscal-service`; NFC-e Regime Normal com IBS/CBS feita em 2026-12-23 — layout do INI IBS/CBS atrás de flag, não confirmado no ACBr; Simples segue pendente da NT).
- **R5 — Estoque concorrente:** reserva por carrinho já existe; falta teste de carga em corrida de checkout.
- **R6 — Provedores reais não exercitados:** sem credenciais/sandbox não se prova gateway, frete nem NF-e em produção.

## 4. Decisões necessárias (com recomendação)

**Confirmado pelo usuário em 2026-12-13 ("pode seguir com os recomendados"): gateway Mercado Pago, frete Melhor Envio, storefront Next.js, e-mail antes de WhatsApp, standalone antes do modo canal.** Pendente: item 4 (NF-e × NFC-e, depende do contador).
**Regra de execução (usuário, 2026-12-13): isto é backlog, não fila ativa — a fila de desenvolvimento atual tem prioridade; as fases E só começam quando a fila corrente for esvaziada ou o usuário priorizar.**

1. **Gateway**: recomendo **Mercado Pago** (PIX + cartão + boleto, sandbox gratuito, boa documentação) como 1º provedor,
   com interface para Asaas/Efí/Pagar.me depois.
2. **Frete**: **Melhor Envio** como agregador (Correios, Jadlog etc. numa só API) + regras próprias.
3. **Storefront**: **Next.js** em repositório-irmão `cactus-loja-web` (ou pasta no monorepo, como `cactus-pdv`).
4. **Documento fiscal da venda online**: confirmar com contador NF-e 55 × NFC-e por UF/destino.
5. **Notificações**: e-mail transacional (SES/SMTP) primeiro; WhatsApp (API oficial) depois.
6. **Modo canal vs standalone**: manter standalone primeiro (decisão de 09/2026), com o modo canal logo em seguida,
   porque é ele que entrega o "sincronizado com o ERP".

## 5. Roadmap (E = e-commerce; pode andar em paralelo com M/A de `mobile-e-autoatendimento.md`)

| Fase | Entrega | Observação |
|---|---|---|
| **E0** | Decisão R1: documento fiscal correto (NF-e 55 para online) | bloqueia ir ao ar |
| **E1** | Pagamentos: `GatewayPagamento` + simulador + Mercado Pago (PIX/cartão/boleto), webhook assinado e idempotente, reembolso | destrava vender de verdade |
| **E2** | Frete: `ProvedorFrete` + simulador + Melhor Envio (cotação/etiqueta/rastreio), regras próprias, retirada na loja, peso/dimensão por variante | |
| **E3** | Notificações transacionais (pedido criado/pago/enviado/entregue, PIX expirando) + templates por loja | |
| **E4** | **Storefront Next.js** (home, categoria+facetas, produto, carrinho, checkout, conta, rastreio) + tema white label + domínio | o que o cliente final enxerga |
| **E5** | Painel do lojista self-service (login próprio por loja, pedidos, catálogo, frete, pagamentos, tema) | hoje só staff Cactus |
| **E6** | Modo canal: sincronização com o ERP (catálogo/preço/estoque ↔ loja; pedido → Venda via saga; financeiro/fiscal/contábil) | "tudo sincronizado" |
| **E7** | Devolução/troca/estorno + pós-venda | |
| **E8** | Conversão: cupons/promoções, avaliações, carrinho abandonado, busca com facetas, SEO/analytics, WhatsApp | |
| **E9** | Plataforma SaaS: planos, cobrança da mensalidade, onboarding self-service, limites, LGPD | |
| **E10** | Marketplaces (Mercado Livre/Amazon/Shopee/Magalu) via hub e app mobile do lojista | depois de E1-E6 |

**MVP vendável = E0 + E1 + E2 + E3 + E4 + E5.** E6 é o que entrega a sincronização com o ERP para o cliente que já usa o Cactus.

## 6. Progresso (2026-12-13)
- **E1 parcial — pagamento com gateway simulado**: `GatewayPagamento` (porta) + `SimuladorGatewayPagamento`;
  `POST /api/v1/carrinhos/{token}/pagamento` (público, idempotente: devolve a cobrança pendente) e
  `POST /api/v1/pagamentos/webhook/{gateway}` (público, assinatura HMAC-SHA256 em `X-Assinatura`, idempotente por
  `(gateway, referência)`, `FOR UPDATE`). Aprovação paga o pedido pelo mesmo caminho do manual (baixa de estoque).
  `PagamentoIntegrationTest` (5 casos, MySQL real); sem o lock, 6 webhooks simultâneos debitavam o estoque 6 vezes
  (provado). **Falta**: adaptador Mercado Pago real (credenciais/sandbox), reembolso, expiração de PIX, pedido
  cancelado com pagamento aprovado depois (hoje só loga "requer reembolso manual"), troca de gateway por loja.
- **E2 parcial — frete com provedor simulado**: `ProvedorFrete` (porta) + `SimuladorProvedorFrete`;
  `GET /api/v1/carrinhos/{token}/frete?cep=` (público) devolve Retirada na loja (grátis) + opções do provedor; o
  checkout (`finalizar-compra`) aceita `servicoFrete` e o servidor RECALCULA o preço (cliente nunca informa valor);
  `valor_frete`, `servico_frete`, `prazo_frete_dias` no pedido (V7) e `valorTotal = subtotal + frete` (o pagamento
  cobra o total com frete). Peso assumido 0,300 kg por unidade sem `pesoKg`. `FreteIntegrationTest` (7 casos).
  **Falta**: Melhor Envio real (token/sandbox), etiqueta e rastreio, dimensões da variante, regras próprias
  (frete grátis acima de X, tabela por região), seleção de provedor por loja.
- **E3 parcial — notificações por e-mail (outbox)**: `notificacao_loja` (V8, única por pedido+evento), gravada na mesma
  transação do marco do pedido (criado, pago, enviado, entregue, cancelado); `NotificacaoPedidoService.despachar` envia em
  lote via porta `EnviadorEmail` (hoje `LogEnviadorEmail`, só log), com até 5 tentativas e depois `FALHA`; agendado a
  cada 30 s. `NotificacaoIntegrationTest` (3 casos). Junto: transições do pedido (`pagar/separar/enviar/entregar/cancelar`)
  e o webhook agora travam o pedido (`FOR UPDATE`); o teste pagar×cancelar em paralelo (3 rodadas) passa, mas NÃO foi
  provado contra o código sem lock (corrida probabilística). **Falta**: SMTP/SES real, templates por loja, WhatsApp,
  aviso de PIX expirando e de carrinho abandonado, e-mail ao lojista, descadastro.
- **E7 parcial — reembolso**: `GatewayPagamento.reembolsar` + `ReembolsoPagamentoService`. Cancelar pedido já pago reembolsa o
  pagamento aprovado (`REEMBOLSADO`) e devolve o estoque; aprovação que chega DEPOIS do cancelamento é reembolsada
  automaticamente (substitui o antigo "só loga"); se o gateway falhar, o cancelamento inteiro é desfeito (502) — o pedido
  nunca fica cancelado sem reembolso. 3 testes novos em `PagamentoIntegrationTest`. **Falta**: reembolso parcial,
  devolução/troca de pedido já enviado, reembolso real no Mercado Pago, estorno financeiro/fiscal no ERP.
- **Expiração de pedido sem pagamento** (fecha parte do E1): `PedidoExpiracaoService` cancela pedidos `AGUARDANDO_PAGAMENTO`
  mais velhos que `cactus.loja.pedido.ttl-pagamento-minutos` (default 120; cron a cada 10 min), liberando a reserva de estoque;
  cada pedido em transação própria com lock; aprovação tardia vira reembolso. Teste em `PagamentoIntegrationTest`.
- **E8 parcial — cupons de desconto**: `cupom_loja` (V9: tipo PERCENTUAL/VALOR_FIXO, valor mínimo, validade, usos máximos),
  CRUD de staff em `/api/v1/cupons` (`LOJA_CONSULTAR`/`LOJA_GERENCIAR`) e `cupom` opcional no `finalizar-compra`. Desconto só
  sobre o subtotal (nunca o frete), limitado ao subtotal; cupom travado `FOR UPDATE` no resgate (5 checkouts simultâneos de
  cupom de uso único → 1 pedido). `valor_desconto`/`cupom_codigo` no pedido. `CupomIntegrationTest` (5 casos).
  **Bug real achado e corrigido junto**: checkouts simultâneos do MESMO e-mail disputavam a criação do `ClienteLoja`
  (UNIQUE loja+email) e davam 409; o controller agora repete até 3 vezes. **Falta**: (uso do cupom já volta ao cancelar/expirar) 
  cupom por produto/categoria/primeira compra, frete grátis, promoções automáticas, avaliações,
  carrinho abandonado (e-mail), busca com facetas, SEO.
- **Frete grátis acima de X** (E2, regra própria): `loja.frete_gratis_acima` (V10; campo em `LojaRequest`/`LojaResponse`).
  Subtotal >= limite zera os serviços do provedor (retirada já é grátis); calculado sempre no servidor, antes de cupom.
  Teste em `FreteIntegrationTest`.
- **E4 storefront — compra completa (2026-12-14)**: carrinho, checkout (frete, cupom, forma de pagamento), código de
  pagamento e acompanhamento em `cactus-loja-web`, via Server Actions e token em cookie httpOnly. Falta: imagens, conta do
  comprador, tema por loja, domínio por loja, SEO.

## E7 — devolução do pedido (2026-12-14)

- `devolucao` (V17, uma por pedido): SOLICITADA → APROVADA → CONCLUIDA, ou RECUSADA. Pedido inteiro; `pedido.data_entrega` marca o início do prazo (7 dias).
- Comprador: `POST /vitrine/{sub}/meus-pedidos/{id}/devolucao` com `X-Sessao-Cliente`. Loja: `/api/v1/devolucoes` (aprovar, recusar com justificativa, concluir com `reporEstoque`).
- Reembolso só na conclusão; falha do gateway desfaz a operação. `valorReembolsado = 0` significa pagamento fora do gateway (acertar manualmente).
- Pendente: parcial/troca, NF-e de devolução (junto da decisão E0 NF-e × NFC-e).

## E6 — modo canal, fatia 1 (2026-12-14)

- Liga por loja: `loja.deposito_erp_id` (depósito da própria `empresaId`). Variante: `produto_erp_id` (único por loja). Só a plataforma vincula.
- Disponível publicado = saldo disponível do depósito − saídas online ainda não aceitas pelo ERP, nunca abaixo do reservado. Preço = `valorVenda` do cadastro (promoção continua local). Edição manual em variante vinculada é sobrescrita.
- Venda paga grava a saída na mesma transação (ERP fora do ar não impede vender). Recusa 4xx fica `REJEITADO` e é retentada; aparece em Lojas > ERP.
- Cliente OAuth2 `loja-virtual-service` (CADASTRO_PRODUTO_CONSULTAR, ESTOQUE_CONSULTAR, ESTOQUE_MOVIMENTAR). Envio e leitura são serializados em memória: **uma instância** do serviço.
- No caminho: entrada de estoque sem custo consumia camadas FIFO (afetava estorno de venda); corrigido no `controle-estoque-service`.

### E6 fatia 2 — conta a receber (2026-12-14)

- `loja.cliente_erp_id` (V19) liga o título; outbox `integracao_financeira` (LANCAR/CANCELAR). Financeiro: `POST /contas-receber/de-pedido-loja` (idempotente) e `/{pedidoId}/cancelar` (409 com baixa).
- O `loja-virtual-service` ganhou `CADASTRO_CLIENTE_CONSULTAR` e `FINANCEIRO_LANCAR`; porta do financeiro em `CACTUS_FINANCEIRO_BASE_URL`.
- Devolução concluída cancela o título mesmo sem repor estoque.

## E8 — avaliações de produto (2026-12-14)

- `avaliacao_produto` (V20). Comprador: `POST /vitrine/{sub}/meus-pedidos/{id}/avaliacoes`; público: `GET /vitrine/{sub}/produtos/{id}/avaliacoes`; loja: `GET/PUT /api/v1/avaliacoes`.
- `notaMedia`/`totalAvaliacoes` no produto da vitrine (a vitrine tem cache de 30 s).

## E6 — vínculo em lote (2026-12-14)

`POST /api/v1/lojas/{id}/erp/vincular-em-lote` (plataforma): liga as variantes ativas soltas ao produto ativo do ERP
pelo GTIN e, sem resultado, pelo SKU = código interno. Não vincula em caso de ambiguidade ou produto já usado na loja;
devolve o motivo por SKU. Botão no modal de integração da loja (tela não vista em navegador).

## E8 — busca com filtros na vitrine (2026-12-14)

`GET /vitrine/{sub}/produtos` aceita `precoMinimo`, `precoMaximo`, `disponiveis`, `atributo=Nome:Valor` (repetível) e
`ordem` (NOME, MENOR_PRECO, MAIOR_PRECO); preço, estoque e atributos valem para a mesma variante. `/facetas` devolve
atributos com contagem de produtos e a faixa de preço da categoria/busca. Na loja, formulário GET que funciona sem
JavaScript. O `sort` do Spring deixou de ser usado nessa rota.

## E8 — desempenho da loja (2026-12-14)

`GET /api/v1/lojas/{id}/analytics?de&ate` (padrão 30 dias, máximo 366; dias no fuso de São Paulo; lojista só a própria).
Venda = pedido pago no período, fora cancelados e devolvidos. Conversão = carrinhos com item criados no período que
foram finalizados. Visto no navegador com um pedido de teste; a tela de devoluções também foi vista (vazia).

## E8 — promoções automáticas (2026-12-14)

É um cupom com `automatico=true` (V21): aplicado no checkout sem código, respeitando mínimo, validade e limite de
usos. Não acumula: entre o cupom digitado e a melhor automática vale o maior desconto, e só o escolhido gasta uso.
A vitrine anuncia as vigentes (`GET /vitrine/{sub}/promocoes`). Cupom e promoção podem ser restritos a uma categoria (V26 `categoria_loja_id`, 2026-12-17): desconto e mínimo contam só os itens dela; por produto também (V27 `produto_loja_id`, tem prioridade sobre a categoria).

## E6 — importar catálogo do ERP (2026-12-14)

`POST /lojas/{id}/erp/importar` (só plataforma; até 100 produtos) cria produto e variante já vinculados, **inativos**,
com nome, descrição, SKU (código interno), GTIN, NCM e preço. Estoque chega na sincronização. Fica de fora: já
vinculado, sem preço, SKU em uso; categoria com atributo obrigatório de variação é recusada. Fotos do ERP (URL) são copiadas com `BaixadorImagemExterna` (só https, IP público, sem redirecionamento, 5 MB; `cactus.loja.importacao.hosts-imagem-permitidos` restringe a hosts).

## E9 — plano, onboarding e LGPD (2026-12-15)

- **Limite de produtos por plano** (`LimitePlanoProdutos`): BASICO 200, INTERMEDIARIO 2000, PREMIUM sem limite
  (`cactus.loja.plano.limite-produtos.*`, 0 = sem limite; números são suposição, confirmar com o comercial). Vale no
  cadastro de produto (422 `LOJA_PLANO_LIMITE_PRODUTOS`) e na importação do ERP (excedente vai para "ignorados").
  `GET /lojas/{id}/uso-plano` alimenta a linha "Plano X: N de M" em Loja Virtual > Produtos.
- **Onboarding**: Nova Loja aceita login e senha inicial do lojista e cria o usuário preso à loja (`usuario.loja_id`).
  Usuário criado pela API, ou com senha redefinida por administrador, nasce com `senha_provisoria` (V19 do
  seguranca); `GET /auth/me` devolve a marca e o ERP abre um modal que não fecha até a troca
  (`POST /auth/minha-senha`, exige a senha atual). Só a tela é bloqueada, a API não.
- **LGPD**: comprador baixa e exclui os próprios dados (`/vitrine/{sub}/meus-dados`, `/minha-conta`); no ERP,
  `POST /clientes/{id}/anonimizar` (422 se a pessoa também é fornecedor, colaborador ou transportadora). Notas fiscais
  e pedidos ficam (obrigação fiscal), sem identificação do comprador. O aviso do carrinho diz que o e-mail serve só
  para guardar o carrinho e um lembrete. Falta: consentimento de marketing (não há envio de marketing hoje).
- **Fica de fora**: cobrança recorrente, e-mail de boas-vindas/redefinição (SMTP), validação do `lojaId` do lojista
  contra o loja-virtual-service no momento do cadastro (um `lojaId` inexistente só resulta em 404 nas telas).

## Loja — vale-troca na devolução (2026-12-15)

- `POST /api/v1/devolucoes/{id}/concluir` aceita `formaReembolso`: `DINHEIRO` (padrão, estorno no gateway como antes) ou `VALE_TROCA`. No vale, nada vai ao gateway: o valor da devolução (inteira ou parcial, com o cupom rateado) vira um cupom `VALOR_FIXO`, uso único, código `VALE-XXXXXXXXXX`, validade 90 dias (`cactus.loja.devolucao.vale-validade-dias`), da própria loja. O código fica em `devolucao.codigo_vale` (V23) e vai no e-mail `DEVOLUCAO_CONCLUIDA` ao comprador.
- Pedido inteiro: os pagamentos aprovados passam a `REEMBOLSADO` (o valor virou crédito; não pode ser estornado de novo). Parcial: o pagamento segue `APROVADO`, como no estorno parcial.
- Decisões tomadas por padrão (não confirmadas com o comercial): 90 dias, uso único, qualquer pessoa com o código usa (código aleatório, não preso ao e-mail), vale não acumula com outro cupom (regra geral do checkout).
- ERP web: o modal de concluir ganhou a escolha; contratos OpenAPI do web (loja-virtual e fiscal) regenerados, o que também passou a checar os tipos da carta de correção. Testado só por teste de integração (11/11) e tsc; modal não visto em navegador.

## E9 — mensalidade do plano da loja (2026-12-15)

Sem gateway: a plataforma cobra por fora e dá baixa aqui. `mensalidade_loja` (V24, única por loja + competência AAAA-MM,
situação ABERTA/PAGA/CANCELADA). `POST /api/v1/mensalidades/gerar?competencia=AAAA-MM` cria uma por loja ativa com plano
pago (idempotente; pula cancelada e loja que começa depois do mês); `PATCH /{id}/pagamento` e `/{id}/cancelamento`
(só plataforma); `GET /api/v1/mensalidades` (lojista só vê as suas). Rotina diária 03:30 gera o mês corrente.
Padrões adotados (suposição a confirmar): R$ 99 / 199 / 399 por plano, vencimento dia 10
(`cactus.loja.mensalidade.valor.*`, `dia-vencimento`). **Suspensão automática desligada**
(`cactus.loja.mensalidade.inadimplencia-dias=0`): ligada, passa a loja a `INADIMPLENTE` — que hoje tira a vitrine do ar — e
pagar ou cancelar a última vencida reativa. Aviso por e-mail ao lojista (V25, `MensalidadeAvisoService`): "gerada" na geração e "vencida" na rotina diária, no e-mail de contato da loja, um por mensalidade/evento, pela mesma fila dos avisos de pedido (sai quando o SMTP estiver configurado). O uso do plano (`GET /lojas/{id}/uso-plano`) devolve `mensalidadesVencidas` e Loja Virtual > Produtos mostra a etiqueta vermelha. Falta: cobrança por gateway (credenciais).
Tela no ERP web: Loja Virtual > Mensalidades (filtro por loja/situação, gerar competência, dar baixa, cancelar; "Vencida" em
vermelho). Vista no navegador em 2026-12-15 (gerar dezembro criou 2 mensalidades, vencidas em vermelho); dados de teste apagados.
Revisão (2026-12-15): gerar só aceita o mês atual ou o próximo (422); data de pagamento futura é recusada (422); só a baixa/cancelamento de mensalidade já vencida além da carência reativa loja suspensa (mexer numa em dia não desfaz suspensão manual); a rotina diária isola cada etapa (uma falha não impede as outras); aviso de vencida só para loja ativa. NFC-e: cartão de crédito leva `tpIntegra=2`.

## Checkout v2 — pagamentos, e-mails e frete (2026-12-20)

Tudo no `loja-virtual-service` (8092), provedor **SIMULADOR** local; adaptadores reais (Mercado Pago, Melhor Envio) existem e ficam
desligados até haver credenciais (`cactus.loja.pagamento.gateway`, config do frete). Migration `V30__checkout_v2.sql`.

### Contrato HTTP (público, credencial = token do carrinho)
| Método e rota | Uso |
|---|---|
| `POST /api/v1/carrinhos/{token}/pagamento` | Inicia o pagamento do pedido do carrinho. Cabeçalho opcional `Idempotency-Key` (≤80 chars): repetir devolve o mesmo pagamento. Sem corpo = forma escolhida no `finalizar-compra`. Corpo opcional `{formaPagamento?, cartaoToken?, parcelas?}` (`formaPagamento` troca a forma; a cobrança em aberto de outra forma é CANCELADA). Resposta 201. |
| `GET  /api/v1/carrinhos/{token}/pagamento` | Pagamento mais recente + `situacaoPedido` (polling da tela do PIX; sugerido a cada 3–5 s). |
| `GET  /api/v1/carrinhos/{token}/pagamento/parcelamento` | `{totalPedido, opcoes:[{parcelas, valorParcela, total, juros, semJuros}]}` conforme a config da loja. |
| `GET  /api/v1/carrinhos/{token}/pagamento/qrcode.png` | PNG do QR do PIX (para `<img>`). |
| `POST /api/v1/carrinhos/{token}/pagamento/simular-confirmacao` | Só SIMULADOR e fora de `prod` (`cactus.loja.pagamento.simulador.confirmacao-habilitada`): faz de conta que o banco avisou (botão "já paguei" de demonstração). |
| `POST /api/v1/pagamentos/cartao/tokens` | Tokeniza o cartão `{numero, titular, validadeMes, validadeAno, cvv}` → `{token, bandeira, finalCartao, validadeMes, validadeAno, expiraEm}` (30 min). Número e CVV nunca são gravados nem devolvidos. 422 para Luhn/validade/CVV/bandeira inválidos. |
| `POST /api/v1/pagamentos/webhook/{gateway}` | Webhook do provedor, HMAC-SHA256 em `X-Assinatura` (SIMULADOR: corpo `{"referencia","status":"APROVADO\|RECUSADO"}`). 401 assinatura inválida, 404 referência desconhecida. Idempotente. |

**Resposta de pagamento** (`PagamentoResponse`): `id, pedidoId, gateway, referenciaExterna, formaPagamento, valor` (já com juros), `situacao`
(`PENDENTE|EM_ANALISE|APROVADO|RECUSADO|EXPIRADO|CANCELADO|REEMBOLSADO`), `codigoPagamento` (compat. v1), `expiraEm`, `situacaoPedido`,
`motivoRecusa`, `valorReembolsado` e **um** destes blocos conforme a forma:
- `pix`: `{copiaECola` (BR Code EMV com CRC16), `qrCodeSvg` (markup pronto), `qrCodePngUrl}` — expira em `expiraEm` (padrão 30 min);
- `boleto`: `{linhaDigitavel` (47 dígitos, DV válidos), `codigoBarras` (44), `vencimento}` (padrão +3 dias, 23:59 BRT);
- `cartao`: `{bandeira, finalCartao, parcelas, valorParcela, valorJuros}`; cartão responde na hora (`APROVADO`/`RECUSADO`/`EM_ANALISE`).

**Cartões de teste (SIMULADOR)**, todos com Luhn válido: `4111111111111111` (Visa, aprova), `5555555555554444` (Master, aprova),
`4000000000000002` (final 0002 → "Cartão recusado pelo emissor"); final `0051` saldo insuficiente, `0005` bloqueado.

### Regras
- **Máquina de estados** (`SituacaoPagamento`): PENDENTE→{APROVADO,RECUSADO,EXPIRADO,CANCELADO,EM_ANALISE}; EM_ANALISE→{APROVADO,RECUSADO,CANCELADO};
  EXPIRADO→APROVADO (PIX pago depois de expirar é aceito; se o pedido já caiu, é reembolsado); APROVADO→REEMBOLSADO.
- **Conciliação**: aprovado com pedido AGUARDANDO_PAGAMENTO → `confirmarPagamento` (baixa a reserva de estoque); com pedido já cancelado → reembolso.
  `iniciar` trava o pedido (`FOR UPDATE`); webhook trava o pagamento.
- **Parcelamento**: por loja (`GET/PUT /api/v1/lojas/{id}/config-pagamento`): `parcelasMax` (12), `parcelasSemJuros` (3), `jurosMensalPercent` (1,99), `parcelaMinima` (5,00),
  `pixExpiracaoMinutos`, `boletoVencimentoDias`, limites do antifraude. Acima das sem-juros, Tabela Price; o total cobrado é parcela×n (os juros não entram no `valorTotal` do pedido — ver pendências).
- **Antifraude** (regras somadas em score): valor ≥ limite de análise (+40) / recusa (+80), e-mail descartável (+30), recusas seguidas no pedido, CPF inválido, parcelamento longo.
  ≥40 → `EM_ANALISE` (lojista decide em `POST /api/v1/pagamentos/{id}/analise {aprovar, motivo?}`); ≥80 → `RECUSADO`.
- **Webhooks**: todo recebimento (inclusive assinatura inválida) fica em `webhook_pagamento`; `GET /api/v1/pagamentos/webhooks?situacao=ERRO` e
  `POST /api/v1/pagamentos/webhooks/{id}/reprocessar` (só plataforma).
- **Reembolso**: `POST /api/v1/pagamentos/{id}/reembolso {valor?}` (parcial ou total; `valorReembolsado` acumulado, não cancela o pedido); cancelar/devolver segue reembolsando tudo que sobrou.
- **Expiração**: job por minuto (`PagamentoExpiracaoService`) marca PIX/boleto vencidos como EXPIRADO. O pedido com PIX/boleto
  pendente dentro da validade não é cancelado pelo TTL de 120 min (2026-12-31: antes o boleto de 3 dias caía em 2 h). O MP recebe
  `date_of_expiration` (mínimo de 31 min); não validado no sandbox.
- **Reembolso idempotente (2026-12-31)**: o campo opcional `jaReembolsado` (total visto na tela) faz o servidor responder 409 se já
  houve outro reembolso. A tela fica no card "Pagamentos" do detalhe do pedido.

### E-mails transacionais (E3)
HTML responsivo pt-BR (`EmailHtml`: faixa na `corPrimaria` da loja, itens, resumo, botão, versão texto): pedido recebido, pagamento confirmado, enviado (com rastreio),
entregue, cancelado e carrinho abandonado, pela outbox `notificacao_loja`. Botões apontam para `{vitrine}/meus-pedidos` e `{vitrine}/carrinho`.
Envio real só com `cactus.loja.email.smtp.host` (+ `port`, `security=STARTTLS|SSL|NONE`, `user`, `password`, `cactus.loja.email.from`, `from-name`); sem isso só loga.

### Frete (E2)
Provedor simulado + adaptador Melhor Envio já existentes (`MelhorEnvioProvedorFrete`, desligado até haver token); mantidos e testados (`FreteIntegrationTest`, `MelhorEnvioProvedorFreteTest`).

**Frete por itens (2026-12-23, V41)** — peso e dimensões (comprimento/largura/altura, cm) em `produto_loja` e `variante_produto_loja`, com padrão por loja (`loja.peso_padrao_kg` + dimensões); resolução campo a campo variante → produto → loja → global (0,300 kg; 16×11×5 cm). `FreteService.itemFrete` monta o `ItemFrete`; `AgrupadorVolumes` agrupa em volumes simples (base = maior comprimento × maior largura, altura preserva o cm³ somado; limite 30 kg por volume, linha mais pesada é dividida) e `VolumeFrete.pesoCobravelKg()` = max(real, cubado = c×l×a/6000). `ProvedorFrete.cotarVolumes` (padrão: soma dos pesos cobráveis → `cotar`); `MelhorEnvioProvedorFrete` envia um `product` por volume (peso, dimensões, `insurance_value`) e tem retry com backoff exponencial para rede/5xx/429 (`max-tentativas` 3, `backoff-ms` 300; `connect-timeout-ms`, `read-timeout-ms`); as propriedades `altura-cm/largura-cm/comprimento-cm` foram removidas (o padrão agora vem da loja). Regras de frete próprias da loja usam o peso cobrável. Testado só com mock (`MelhorEnvioProvedorFreteTest`, `AgrupadorVolumesTest`, `FreteDimensoesCupomIntegrationTest` com provedor gravador).

**Cupom `FRETE_GRATIS`** (sem migration de dados; V41 só documenta o tipo): `valor` 0, vale para o pedido todo (sem produto/categoria; mínimo e validade valem). `POST /frete/cotacao` aceita `cupom` e `GET /carrinhos/{token}/frete?cupom=` simula sem gastar uso. No checkout o frete cotado é zerado, `valorDesconto` fica 0 e 1 uso é consumido — só se havia frete a abater (retirada ou frete já grátis por valor não gasta uso). Não acumula com desconto: vale o maior benefício (frete em R$ × desconto). Promoções automáticas FRETE_GRATIS não aparecem no anúncio de promoções da vitrine. O storefront não precisa mudar (campo `cupom` é opcional; ainda não é enviado na cotação — pendência de UX).

### Pendências
Juros do parcelamento fora do `valorTotal` do pedido/financeiro; cartão no Mercado Pago (hoje só PIX/boleto lá — ver abaixo); envio SMTP testado só contra servidor falso (nunca contra um provedor real).


## Vitrine v2 (API)

API pública (sem token) do `loja-virtual-service`, base `/api/v1/vitrine/{subdominio}`. Swagger: tags "Vitrine (público)" e "Vitrine v2 (público)". Migration `V32__indices_vitrine_v2.sql` (índices por loja/situação/categoria/marca/data, preço da variante, nota, item_pedido por variante, pedido por loja/situação).

### `GET /produtos` (paginado: `page`, `size` ≤ 100, padrão 24; `totalRegistros` = "Mostrando N produtos")
Filtros (todos opcionais, combinam em E):
- `categoriaId` (repetível) — **inclui todas as descendentes** em qualquer profundidade (raiz → folhas);
- `busca` — termos separados por espaço, todos precisam casar em nome, marca ou nome da categoria; ignora acento e maiúscula (collation `utf8mb4_0900_ai_ci`); `%` e `_` são literais;
- `marca` (repetível), `precoMinimo`, `precoMaximo` (preço efetivo da variante), `notaMinima` (1–5, média ≥ N), `promocao` (alias `emPromocao`), `freteGratis` (menor preço do produto ≥ limite da loja), `disponiveis`, `atributo=Nome:Valor` (repetível, ex. `atributo=Cor:Azul`).
- `ordem`: `RELEVANCIA` (padrão: início do nome → contém → mais vendidos), `NOME`, `MENOR_PRECO`, `MAIOR_PRECO`, `MAIS_VENDIDOS`, `MELHOR_AVALIADOS`, `LANCAMENTOS`, `MAIOR_DESCONTO`.

Item (`ProdutoVitrineResponse`): `id, categoriaId, categoriaNome, nome, descricao, marca, precoAPartirDe` (por), `precoDe` (cheio, só em promoção), `descontoPercentual`, `emPromocao`, `novo` (≤ 30 dias), `freteGratis`, `vendidos` (pedidos PAGO/EM_SEPARACAO/ENVIADO/ENTREGUE), `notaMedia`, `totalAvaliacoes`, `imagemPrincipalId`, `imagens`, `cores`, `atributosResumo` (nome → valores), `disponivel`, `variantes[]`.

### `GET /facetas?categoriaId=&busca=`
Sobre o universo categoria+busca (os demais filtros não escondem opções): `precoMinimo, precoMaximo, totalProdutos, categorias[{id,nome,total}]` (soma as descendentes em todos os níveis), `marcas[{valor,total}]`, `atributos[{nome,valores[{valor,total}]}]` (inclui "Cor"), `notas[{estrelasOuMais:4|3|2|1,total}]`, `emPromocao, freteGratis, disponiveis`.

### Descoberta
- `GET /busca/sugestoes?q=` — `{termo, produtos[{id,nome,marca,categoriaNome,preco,imagemId}] (6), categorias[{id,nome}] (4), marcas[] (4)}`; `q` com menos de 2 caracteres devolve listas vazias.
- `GET /produtos/mais-vendidos?categoriaId=&limite=8`
- `GET /produtos/{id}/relacionados?limite=8` — mesma categoria (com filhas) por mais vendidos; completa com a mesma marca.
- `GET /produtos/{id}/quem-comprou-tambem?limite=8` — produtos dos mesmos pedidos; sem histórico cai nos relacionados.

### Avaliações
- `GET /produtos/{id}/avaliacoes?nota=&ordem=RECENTES|MELHORES|PIORES&page=&size=` (≤ 50) → `{autor (primeiro nome), nota, comentario, resposta, data}`.
- `GET /produtos/{id}/avaliacoes/resumo` → `{notaMedia, total, distribuicao{5..1}}`.
- Envio já existia: `POST /vitrine/{sub}/meus-pedidos/{pedidoId}/avaliacoes` (comprador logado, pedido entregue, uma por produto).

### Frete sem carrinho
`POST /frete/cotacao` `{cep, itens:[{varianteId, quantidade}]}` → `{cep, subtotal, freteGratisAcima, faltaParaFreteGratis, opcoes[{servico,nome,valor,valorOriginal,prazoDias,gratis}]}` com `RETIRADA_NA_LOJA`, `ECONOMICO`, `PADRAO`, `EXPRESSO` (simulador; Melhor Envio quando configurado). Acima do limite da loja todos os serviços do provedor saem com `valor` 0 (e `valorOriginal` do provedor), igual ao checkout, que recalcula tudo no servidor. CEP inválido → 422; variante de outra loja/inativa → 404.

### Não feito / decisões
- Favoritos: ficam no navegador do comprador (sem API).
- "Mais vendidos" e nota são calculados por subconsulta indexada (adequado até dezenas de milhares de produtos por loja); com volume maior, denormalizar contadores em `produto_loja`.
- Teste: `VitrineV2IntegrationTest` (Testcontainers MySQL).

## Massa de demonstração (loja virtual) — 2026-12-20
Scripts em `tools/massa-demo/`: `loja_massa.py` (orquestrador, **idempotente**), `loja_catalogo.py` (dados: marcas e produtos fictícios, GTIN EAN-13 válido prefixo 78999) e `loja_img.py` (ilustrações próprias em Pillow).
- **Lojas**: `cactus-tech` (eletrônicos/gamer, teal `#0d9488`, 65 produtos, 13 categorias-folha sob 8 raízes, frete grátis acima de R$ 299), `boutique-maria` (moda, vinho `#9f1239`, 43 produtos, 7 categorias, frete grátis > R$ 399) e `mercadinho-cactus` (alimentos, 14 produtos, verde). Todas com logo gerado.
- **Produtos**: 1–4 variantes (Cor/Conectividade/Capacidade/Tamanho… como atributos LISTA que geram variação), SKU, GTIN, ~25% em promoção, alguns esgotados, 3–6 imagens por produto (cores alternam entre variantes).
- **Imagens**: ILUSTRAÇÕES DE DEMONSTRAÇÃO geradas por código (fundo cinza de estúdio, sombra suave) — **não são fotos reais; o lojista deve substituí-las**. O mercadinho **não** usa fotos do Open Food Facts (sem GTIN real nem acesso a rede nesta rodada): também ilustrações; se passar a usar OFF, registrar a atribuição CC-BY-SA.
- **Cupons**: percentual, valor fixo, por categoria (automático `SSD15`), expirado (`BLACK2025`, `LIQUIDA25`), esgotado (`ULTIMAS5`). O tipo `FRETE_GRATIS` existe desde 2026-12-23 (ver seção Frete); a massa não tem cupom desse tipo, o frete grátis vem de `freteGratisAcima` da loja.
- **Pedidos** (via API carrinho→checkout→painel) em todos os estados, com datas espalhadas nos últimos 75 dias; e-mails `@demo.cactus`.
- **Avaliações**: ~5.200 (notas 1–5 em distribuição realista, textos em pt-BR, produtos populares com 40–200, alguns sem nenhuma) inseridas direto no MySQL local (`avaliacao_produto`/`cliente_loja`, `criado_por='massa-demo'`) porque a API só permite avaliar com pedido entregue de cada comprador.
- **Como rodar** (a partir de `tools/massa-demo`, serviços 8082/8092 no ar, container `cactus-mysql`): defina `CACTUS_DEMO_USER`, `CACTUS_DEMO_PW_FILE` (arquivo com a senha, fora do git) e opcionalmente `CACTUS_DEMO_CACHE` (pasta do cache de imagens); `python loja_massa.py` (todas as etapas) ou `python loja_massa.py lojas catalogo cupons pedidos avaliacoes validar`. A geração de imagens usa vários processos (~500 imagens, alguns minutos).
- **Cuidado**: reconstruir o jar (`mvn package`) com o serviço `loja-virtual-service` no ar derruba/trava a JVM (classes carregadas de um jar trocado); reinicie com `python stack.py derrubar|subir loja-virtual-service`.

## Painel do lojista (2026-12-20)

Backend novo no `loja-virtual-service` (migration V31, IT `PainelLojistaIntegrationTest`, 7 casos):
- **Banners da home** (`BannerController`, `/api/v1/banners`): CRUD, agendamento início/fim, posição HERO/FAIXA, reordenar, imagem (3 MB). Público: `GET /api/v1/vitrine/{sub}/banners` (só vigentes, HERO antes de FAIXA) e `.../banners/{id}/imagem` (`BannerVitrineController`).
- **Marca** (`loja_personalizacao`): cor secundária/destaque, slogan, aviso do topo, sobre, WhatsApp/Instagram/Facebook, rodapé; cor primária continua em `loja`. `GET/PUT /api/v1/lojas/{id}/personalizacao`; público `GET /api/v1/vitrine/{sub}/personalizacao`.
- **Painel**: `GET /lojas/{id}/painel` (fila de pedidos por etapa, devoluções e avaliações pendentes, estoque baixo/zerado, produtos sem foto, faturamento do período anterior); `GET /pedidos/quadro` (kanban, 30 por coluna + total real).
- **Edição em lote**: `PATCH /produtos-loja/lote` (situação, categoria, reajuste % de preço/promoção; tudo ou nada). **Imagens**: `PUT /produtos-loja/{id}/imagens/ordem`.

ERP web (`features/loja-virtual/painel/`): Visão geral (KPIs com variação, pendências clicáveis, gráfico por dia, mais vendidos), Pedidos em quadro/lista com ações (confirmar pagamento, separar, enviar com rastreio, entregar, cancelar), Banners (arrastar para ordenar, upload), Marca e textos (com prévia), edição em lote na lista de produtos, upload múltiplo por arrastar e soltar com reordenação nas imagens do produto. Validado ao vivo com a massa da Boutique Maria.
Pendente: cupons/avaliações/devoluções já tinham telas (não refeitas); variantes seguem no form do produto; sem teste automatizado de front para as telas novas.

## Storefront v2 — front reescrito (cactus-loja-web, 2026-12-20)

Reescrita completa do `cactus-loja-web` (Next 16 / React 19, CSS próprio sem dependências novas) no nível de marketplace, sobre a Vitrine v2 e o Checkout v2 da API.

**Design system** (`src/app/globals.css`): tokens derivados da `corPrimaria` (`src/lib/tema.ts` garante contraste AA: cor clara ganha texto escuro, cor média é escurecida até o branco ficar legível; `--marca-escura` para fundos grandes), claro/escuro (alternador + `prefers-color-scheme`, script no `<head>` sem flash), foco visível, `prefers-reduced-motion`, skeletons, estados vazios/erro, "pular para o conteúdo". Personalização da loja (`/personalizacao`): cor, texto do anúncio, slogan, sobre, redes e texto do rodapé; banners (`/banners`, HERO em carrossel e FAIXA em cards; imagem via `/banner/[id]`).

**Telas**: home (hero/banners, vantagens, categorias, faixas mais vendidos / ofertas / novidades / mais bem avaliados, vistos recentemente), `/produtos` (listagem com sidebar recolhível: categoria em árvore com contagem, preço por faixas e mín/máx, marca, cores em bolinhas e demais atributos, avaliação, frete grátis/promoção/só disponíveis; chips de filtros ativos com "Limpar tudo"; 7 ordenações; paginação numerada; tudo na URL; no celular os filtros viram bottom sheet), `/produtos/[id]` (galeria com zoom e miniaturas, variantes por cor/tamanho com preço e disponibilidade ao vivo, frete por CEP via `POST /frete/cotacao`, avaliações com distribuição, filtro por nota e ordenação, relacionados e "quem comprou, levou também", JSON-LD, barra de compra fixa no celular), gaveta do carrinho + `/carrinho` (cupom guardado, frete por CEP com "faltam R$ X para frete grátis"), `/checkout` em 4 etapas (identificação → entrega → pagamento → revisão; CPF/CEP/e-mail/telefone validados, ViaCEP via rota do servidor com fallback, frete real da API), `/pedido` (PIX com QR e copia-e-cola + contagem + polling a cada 4 s; boleto; cartão tokenizado com parcelamento da API e tratamento de recusa; troca de forma de pagamento), `/favoritos` (localStorage), 404/erro.
**Segurança**: o navegador só fala com o site; token do carrinho/pedido em cookie httpOnly; dados do cartão passam pela rota `/api/pagamento` só em trânsito (tokenizados na API, nunca gravados/logados); chave de idempotência por tentativa. `LOJA_PAGAMENTO_DEMO=1` habilita o botão "já paguei" (só com provedor simulado; nunca em produção).
**Sem JavaScript**: busca, filtros (botão "Aplicar"), ordenação, paginação, carrinho (± e remover), adicionar ao carrinho, login por link e checkout em página única (frete por `?cep=`) continuam funcionando; o que exige JS: gaveta, autocomplete, zoom, favoritos, etapas do checkout, PIX ao vivo e cartão.
**Validado** (Edge via Playwright, loja `cactus-tech`, 1440/1024/390 px): fluxo completo home → categoria/filtro → produto → gaveta → carrinho → checkout 4 etapas → pedido, com PIX (QR real, "já paguei") e cartão 4111… aprovado; sem overflow horizontal; modo escuro.
**Pendências / limites**: frete "econômico/expresso" como filtro da listagem não existe na API (só frete grátis); favoritos não sincronizam entre aparelhos; imagem do carrinho/gaveta não existe (o carrinho da API não devolve produto); carrossel de banners testado só com dados simulados (sem banner cadastrado na massa); não validado em celular físico; sem testes automatizados de front.

## White label (API) — 2026-12-20

Loja adaptável ao perfil de cada cliente. Migration `V34__white_label_tema_cms.sql` (`loja_tema`, `loja_bloco_confianca`). Páginas institucionais, menus, SEO, GA/Pixel e **domínio próprio** (único por loja) são do painel de configuração (`loja_configuracao`, `loja_pagina`, `loja_menu_item`, V40, `ConfiguracaoLojaController` etc.); o `/tema` apenas os agrega.

**Público (só GET, sem token)**
- `GET /api/v1/vitrine/{sub}/tema` — resposta única: `loja` (com `dominioProprio`), `marca` (URLs de logo claro/escuro, favicon, imagem social; `?v=` muda a cada troca), `cores` (primária, secundária, destaque, fundo, texto, fundo/texto escuros), `estilo` (fonte + `fonteUrl` Google Fonts, `raioBorda` 0–32, `estiloBotao` ARREDONDADO/QUADRADO/PILULA, `estiloCard` PLANO/BORDA/SOMBRA, `densidade`, `modoTema` CLARO/ESCURO/AUTOMATICO, `colunasGrade` 2–6), `homeSecoes` (ordem + ativa: BANNERS, BENEFICIOS, CATEGORIAS, DESTAQUES, PROMOCOES, MARCAS, NEWSLETTER; sem registro = todas ativas; seção omitida no PUT = oculta), `cssCustomizado`, `seo`, `localizacao` (moeda, idioma), `textos` (slogan, avisoTopo/avisoLink, textoParcelamento, sobre, rodapé, parcelas), `redes`, `menuCabecalho`, `menuRodape`, `blocosConfianca`, `paginas` (publicadas; conteúdo em `/api/v1/vitrine/{sub}/pagina/{slug}` do painel de configuração). Cache público de 1 min.
- `GET /api/v1/vitrine/{sub}/marca/{logo-escuro|favicon|imagem-social}` (cache 1 dia; logo claro segue em `/logo`).
- `GET /api/v1/vitrine/dominio/{host}` → `{subdominio}` para o storefront resolver o tenant pelo host.

**Painel** (`LOJA_CONSULTAR`/`LOJA_GERENCIAR`, isolado por `lojaId` do token)
- `GET|PUT /api/v1/lojas/{id}/tema` — PUT substitui tudo (nulo = padrão). Cores primária/secundária/destaque e `avisoTopo` gravam nas tabelas de marca já existentes (uma fonte de verdade).
- `PUT|GET|DELETE /api/v1/lojas/{id}/marca/{tipo}` — upload multipart `arquivo` (JPEG/PNG/WebP por assinatura; logo-escuro 1 MB, favicon 256 KB, imagem-social 2 MB; metadados removidos).
- `GET|PUT /api/v1/lojas/{id}/blocos-confianca` — lista substitui a anterior, máx. 8, ícone `[a-z0-9-]`.

**Regras de segurança**: fonte só da lista (Inter, Roboto, Open Sans, Lato, Montserrat, Poppins, Nunito, Playfair Display, Lora, Merriweather, Raleway, Oswald, DM Sans, Work Sans, Source Sans 3, Rubik, Manrope, Sistema); CSS próprio ≤ 5000 caracteres, comentários removidos, **recusado** (422) se tiver `@import`, `@charset`, `expression(`, `javascript:`, `behavior`, `-moz-binding`, `<`, `>`, `\`, `&#` ou `url()` que não seja https/caminho interno — o storefront deve injetar dentro de um escopo (`<style>` com `nonce`/CSP) e nunca como HTML; moeda (BRL, USD, EUR, GBP, ARS, CLP, COP, MXN, PEN, UYU) e idioma (pt-BR, pt-PT, en-US, en-GB, es-ES, es-MX, es-AR) por lista.

**Validado**: `WhiteLabelIntegrationTest` (4) + `ConteudoSeguroTest` (2), MySQL 8 em Testcontainers e disco real: padrão sem registro, tema completo → `/tema` público com menus/páginas/SEO/blocos/domínio, recusas, upload/serving/remoção das 3 imagens e isolamento entre lojas.

**Não feito / decisões**: editor markdown — as páginas do painel de configuração guardam texto puro (a vitrine não interpreta HTML); se o lojista digitar markdown, o storefront pode renderizá-lo com um parser que desabilite HTML bruto. Favicon `.ico` não aceito (PNG/WebP). Verificação de DNS do domínio próprio não existe (só formato e unicidade).

## QA ponta a ponta do storefront (2026-12-20)
- **Juros do parcelamento no `valorTotal`**: V33 adiciona `pedido.valor_juros`; `Pedido.aplicarJuros()` recalcula `valorTotal = total sem juros + juros`
  (idempotente — a base do parcelamento é sempre `getValorTotalSemJuros()`, então tentar de novo não compõe juros). Cartão aplica os juros da opção
  escolhida; PIX/boleto zeram. Testes em `CheckoutV2IntegrationTest`.
- **"Nx sem juros" vem da config da loja**: `GET /vitrine/{sub}` devolve `parcelasSemJuros`, `parcelasMax` e `parcelaMinima`; o storefront usa `textoParcelas()`
  (respeita a parcela mínima e some quando não há parcelamento sem juros). Antes era a constante 3 no front.
- Achados corrigidos no front: busca do cabeçalho estourava 6 px na horizontal em 390 px; tema escuro não existia no menu mobile.
- Pendente (white label): logo sem variante escura fica ilegível no tema escuro.
- QA local com MySQL descartável em Docker (porta 3307) porque o MySQL local estava no limite de 151 conexões (14 serviços × 10 conexões ociosas do pool).

## Admin completo do lojista (2026-12-20)
Levantamento x Shopify/Nuvemshop/Tray: já havia pedidos (kanban), produtos/variantes/fotos, categorias/atributos, cupons (incl. automáticos por categoria/produto), devoluções, avaliações, banners, marca, desempenho. Entregue agora (backend V40 + `features/loja-virtual/admin`):
- **Aparência** (`TemaEditorPage`): consome `GET/PUT /lojas/{id}/tema` e `PUT /lojas/{id}/marca/{tipo}` (agente white label), com prévia ao vivo claro/escuro.
- **Páginas e menus** (`/paginas-loja`, `/menus-loja`, públicos em `/vitrine/{sub}/institucional` e `/paginas/{slug}`; texto puro, sem HTML).
- **Promoções** (faixas progressivas = cupons automáticos), **Frete** (grátis acima de X, retirada configurável, tabela por faixa de CEP em `/fretes-loja`, integrada à cotação e ao checkout), **Pagamentos** (liga/desliga PIX/cartão/boleto em `config-pagamento`; checkout recusa forma desligada), **Clientes**, **Carrinhos abandonados**, **Estoque** (ajuste rápido), **SEO/domínio/e-mails** (`/lojas/{id}/configuracao`), **Equipe e papéis** (`/usuarios-loja`: cadastro e papel; login/convite ainda no seguranca-service).
- Testes: `AdminLojaIntegrationTest` (5, MySQL real). Pendências: cupom de frete grátis por código, aplicar o papel da equipe no JWT, exportar relatório de vendas na tela (endpoint `/relatorios/pedidos-loja-periodo` já existe), uso do domínio próprio no roteamento do storefront.

## Papéis da equipe aplicados no painel (2026-12-22)
- `PapelLojaInterceptor` + `PoliticaPapelLoja` (loja-virtual-service, `config/`): token de lojista (claim `lojaId`) cujo `login` (ou `sub`) casa com o e-mail de um `loja_usuario` passa a ser limitado pelo papel. ADMINISTRADOR: tudo (único que altera equipe, tema/marca, config de pagamento, configuração, integração ERP, reembolso); GERENTE: tudo menos o que é só do ADMINISTRADOR (consulta equipe); PEDIDOS: pedidos, devoluções, clientes, carrinhos abandonados, relatórios + leitura de estoque; CATALOGO: produtos, categorias, variantes, estoque; MARKETING: avaliações, banners, cupons, páginas, menus.
- Compatível: sem registro na equipe, token sem `lojaId` (staff) ou caminho sem regra = comportamento anterior (só authorities). Cadastro inativo é negado (403). Fluxo OAuth do seguranca-service não foi alterado. Testes: `PapelEquipeLojaIntegrationTest`.
- **Próximo passo — convite por e-mail:** ao criar o membro, gerar token de convite (hash + validade) e enviar e-mail com link; o aceite cria/vincula o usuário no seguranca-service (com claim `lojaId`) e define a senha. Hoje o usuário de login ainda é criado à parte, com e-mail igual ao cadastrado na equipe.


### PIX expirando e cartão no Mercado Pago (2026-12-22)
- **Feito (PIX)**: a tela `/pedido` (`PagamentoPedido.tsx`) mostra contagem regressiva, aviso "PIX expirando" nos últimos 5 min e, ao zerar,
  troca para "PIX expirado" com botão **Gerar novo PIX** (usa o `POST /carrinhos/{token}/pagamento` existente). Ajuste no backend:
  `PagamentoService.iniciar` agora expira na hora um PIX/boleto PENDENTE já vencido pelo relógio (o job roda só 1x/min) e gera cobrança nova,
  em vez de devolver o código vencido (teste `pixVencidoPeloRelogioAntesDoJobGeraNovoPixAoReiniciar`).
- **Cartão no Mercado Pago — NÃO implementado; o que falta** (nada disso é viável sem conta/sandbox do MP):
  1. Chave pública (`public-key`) do MP exposta por um endpoint da loja e o **MP.js** no storefront para tokenizar no navegador
     (hoje o `/api/pagamento` recebe número/CVV e tokeniza na API local — aceitável só com o SIMULADOR; com MP real o número nunca pode passar pelo servidor).
  2. `PagamentoService.cobrarCartao` valida o token com o `CartaoTokenService` local; com MP o token é do MP e precisa de um caminho que o aceite
     sem validação local, mais `payment_method_id` (bandeira) e `issuer_id` vindos do MP.js e `installments`.
  3. `MercadoPagoGatewayPagamento.cobrar(SolicitacaoCobranca)`: `POST /v1/payments` com `token`, `installments`, `payment_method_id`, `payer.email`, tratando
     `status` approved/rejected/in_process (+ `status_detail` → `motivoRecusa`), testável com `MockRestServiceServer` como o PIX.
  4. Validar no sandbox (cartões de teste do MP, webhook assinado) antes de ligar `cactus.loja.pagamento.mercado-pago.enabled`.

## E8 — carrinho abandonado: consentimento, limites e recuperação (2026-12-28)

- Só envia com `carrinho.lembrete_consentimento_em` (formulário do carrinho, `PUT /contato`); login no app não é consentimento de e-mail.
- Limites por e-mail e loja: `cactus.loja.carrinho.lembrete-max-dia` (1) e `lembrete-max-semana` (3); não envia a quem comprou depois ou se descadastrou.
- Links do e-mail usam `lembrete_token`: `POST /carrinhos/lembretes/recuperar` (reabre e reserva o que houver) e `/lembretes/descadastro` (lista só com SHA-256). A loja só executa no POST.
- Carrinhos anteriores à V56 não têm consentimento registrado e não recebem lembrete.
