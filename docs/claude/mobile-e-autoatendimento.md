# ANÁLISE: MOBILE, MÓDULO INTELIGENTE E PDV DE AUTOATENDIMENTO (2026-12-13)

Pedido do usuário: (1) módulos no mobile para o administrador acompanhar de longe (estoque, resumo financeiro);
(2) um módulo "inteligente" que ajude a empresa que adquirir o Cactus ERP; (3) **PDV de autoatendimento**,
diferencial frente à concorrência (o cliente se serve e fecha a própria compra com rapidez).
Este documento é análise/proposta — nada foi implementado. Decisões pendentes no fim.

## 1. O que já existe e é reaproveitável

| Peça | Estado | Serve a |
|---|---|---|
| `business-intelligence-service` | indicadores de estoque (valor, curva ABC), faturamento diário e por dimensão, ETL | mobile admin, insights |
| `financeiro-service` | contas a receber/pagar, fluxo de caixa, títulos em aberto, bancos | resumo financeiro mobile |
| `controle-estoque-service` | saldo por depósito, reserva, movimentação, inventário | acompanhamento de estoque |
| `contabilidade-service` | motor de contabilização, estorno | DRE/indicadores |
| `loja-virtual-service` | carrinho público por token, checkout, pedido, reserva de estoque, NFC-e (Simples) | base do **Scan & Go** |
| `fiscal-service` | NFC-e/NF-e, saga de numeração | emissão no autoatendimento |
| `cactus-pdv` | PDV JavaFX; TEF com máquina de estados e simulador (ver `cactus-pdv/TEF.md`) | **quiosque** |
| `sincronizacao-service` + `ERP ↔ PDV` | pull de cadastros, push de vendas | catálogo/preço no quiosque |
| `seguranca-service` | OAuth2 auth-code+PKCE, RBAC por empresa | login mobile |
| `cactus-erp-web` | React+Vite+AntD, agora com dark mode | base de PWA |

Lacunas relevantes: **não há push/notificação nenhuma**, nem alertas (RabbitMQ aparece nos logs do financeiro
mas sem broker local — ver "Riscos"), nem camada de agregação pensada para tela pequena.

## 2. Mobile do administrador ("acompanhar de longe")

### Decisão de tecnologia — recomendação: PWA primeiro, app nativo só se provar necessidade
- **PWA** (mesmo `cactus-erp-web`, rotas `/m/*` com layout mobile-first): reaproveita login, RBAC, tema escuro,
  sem loja de apps, instalável na tela inicial, **Web Push** (Android e iOS 16.4+ quando instalado).
- Nativo (Expo/React Native) só se surgir necessidade real de câmera avançada, biometria nativa ou background
  sync. Para o administrador, PWA cobre 95%. O leitor de código de barras do Scan & Go é a exceção (ver §4).

### Backend: um `mobile-bff-service` fino (BFF) — não expor 12 serviços ao celular
- Agrega chamadas (estoque + financeiro + vendas) em **1 request** por tela, com cache curto (30–60 s) e payload
  enxuto (rede móvel). Sem regra de negócio: só composição, projeção e RBAC.
- Auth: mesmo Resource Server; o token do usuário é repassado (nada de client_credentials para dado de usuário).
- Escopo por empresa/filial do usuário (já existe em `usuario_papel_empresa`).

### Telas (MVP, em ordem de valor)
1. **Painel do dia**: faturamento hoje × ontem × mesmo dia semana passada, ticket médio, nº de vendas, por canal
   (BI já tem). Cards com variação (seta + sinal, não só cor).
2. **Financeiro**: saldo de caixa/bancos, a receber e a pagar hoje/7 dias/vencidos, fluxo de caixa projetado 30 dias.
3. **Estoque**: valor em estoque, itens abaixo do mínimo, ruptura, curva A em risco, saldo por depósito e consulta
   rápida por produto (leitor de código de barras via câmera, `BarcodeDetector` quando disponível).
4. **Alertas** (push): caixa com divergência, venda cancelada acima de X, conta vencendo, estoque mínimo,
   queda de faturamento fora do padrão, NF-e rejeitada, sincronização PDV parada.
5. **Aprovações** (fase 2): liberar desconto/cancelamento/compra acima de limite com 1 toque.

### Alertas — motor de regras (novo, serve ao mobile e ao módulo inteligente)
`notificacao-service` (ou módulo do BFF): regras configuráveis por empresa (métrica, condição, limiar, destinatários,
canal: push/e-mail), avaliadas por agendamento sobre o BI + eventos de domínio. Persistir a notificação (central de
alertas no app) e deduplicar (não repetir o mesmo alerta a cada ciclo). Comece com 5–6 regras prontas e ligáveis.

## 3. Módulo inteligente — "Cactus Insights" (diferencial real, baseado em dados que o ERP já tem)

Princípio: **inteligência determinística e explicável primeiro** (estatística simples, regras), IA generativa só
na camada de interação. Evita custo, alucinação e caixa-preta num sistema financeiro/fiscal.

| Capacidade | O que faz | Dado de entrada | Complexidade |
|---|---|---|---|
| **Sugestão de compra / ponto de reposição** | quanto e quando comprar por item, considerando giro, lead time do fornecedor, sazonalidade | movimentação de estoque, compras | média — maior retorno direto |
| **Previsão de demanda** | média móvel/suavização exponencial com sazonalidade semanal | vendas por produto/dia (BI) | média |
| **Fluxo de caixa projetado** | recebíveis + pagáveis + recorrências + previsão de vendas | financeiro | média |
| **Detecção de anomalias** | cancelamentos, descontos, divergência de caixa, estoque negativo, preço fora do padrão (desvio sobre a média por operador/loja) — também **antifraude do autoatendimento** | vendas PDV, caixa | média |
| **Estoque parado / curva ABC acionável** | o que está encalhado, capital imobilizado, sugestão de promoção | estoque + vendas | baixa (ABC já existe) |
| **Margem e preço** | produtos vendidos abaixo da margem alvo, impacto de reajuste de fornecedor | custo + preço | baixa |
| **Pergunte ao ERP** (linguagem natural) | "quanto vendi esta semana vs. a anterior?" → consulta os endpoints do BI via ferramentas, responde com a fonte | BI/financeiro | média — **depende de decisão do §6** |

Recomendação de ordem: **alertas → sugestão de compra + estoque parado → anomalias → fluxo projetado → Pergunte ao ERP**.
"Pergunte ao ERP" deve operar **somente leitura**, via ferramentas tipadas sobre o BFF (nunca SQL livre), respeitando
RBAC/empresa do usuário, citando a fonte do número. Se usar a API da Anthropic: o dado do cliente sai do ERP para
um provedor externo — exige consentimento por contrato/LGPD e opção de desligar por empresa.

## 4. PDV de autoatendimento (o diferencial) — recomendação em duas camadas

Duas modalidades que o mercado de varejo usa, e que se complementam:

**A) Quiosque de autoatendimento (self-checkout)** — terminal fixo na loja: o cliente escaneia os itens, paga
(TEF cartão / PIX) e retira o cupom. Reaproveita o `cactus-pdv`:
- **Modo quiosque** no PDV atual (JavaFX): tela touch simplificada, fluxo guiado, sem acesso a menus de operador,
  mesmo motor de venda, NFC-e, TEF (já com máquina de estados, CNF/NCN, recuperação de pendência) e sincronização.
  É o caminho mais rápido e menos arriscado: nenhum fluxo fiscal/TEF novo.
- **Estação de supervisão**: um operador acompanha N quiosques (fila de "intervenções": item de venda restrita,
  divergência de peso, erro de leitura, pedido de ajuda) e libera com senha/crachá.

**B) Scan & Go no celular do cliente** — o cliente escaneia produtos com o próprio telefone e paga no app
(PIX/cartão online), passa por uma conferência (porta/amostragem) e sai. Reaproveita o `loja-virtual-service`
(carrinho por token, checkout, reserva de estoque, NFC-e) com um canal "loja física". Menor custo de hardware,
**maior risco de perda** — só vale com o antifraude do §3 e política de conferência por amostragem.

### Requisitos de negócio que diferenciam de verdade (e que concorrência simples não cobre)
- **Prevenção de perdas**: conferência de peso (balança no ponto de ensacamento) quando houver hardware; auditoria
  aleatória configurável por operador/loja; score de risco por cesta (anomalias §3) que dispara conferência.
- **Itens restritos**: bebida alcoólica/tabaco → chamada de supervisor para checar idade (campo no cadastro de
  produto; **o ERP precisa de flag `exige_verificacao_idade`**, e a sincronização levá-la ao PDV).
- **Produtos sem código de barras** (hortifrúti/padaria): busca visual por categoria/imagem e pesagem integrada.
- **Resiliência**: o quiosque precisa continuar vendendo com o ERP fora do ar (o PDV tem banco local e sincroniza
  com o ERP, mas o comportamento offline completo **não foi auditado** aqui — confirmar em A1) e **nunca** deixar TEF aprovado sem CNF/NCN (resolvido no TEF atual).
- **Acessibilidade e rapidez**: botões grandes, contraste alto (dark mode ajuda), áudio opcional, timeout de
  sessão com aviso, fluxo de ≤ 4 toques para itens comuns. Métrica-alvo: tempo médio de atendimento.
- **Fiscal**: NFC-e normal; cupom por e-mail/WhatsApp/QR em vez de papel (opção).
- **Pagamento**: PIX com QR dinâmico (reduz fila de cartão), TEF cartão presente; depende do módulo
  **Recebíveis de cartão/PIX** do BACKLOG e do contrato proposto em `cactus-pdv/TEF.md`.

### Modelo de dados/serviços novos (mínimos)
- `produto`: `exige_verificacao_idade`, `peso_variavel`, imagem (já há URL) — sincronizados ao PDV.
- Quiosque: reutiliza `dispositivo`/`terminal` do PDV (agora filtráveis no ERP) com `tipo_terminal = AUTOATENDIMENTO`.
- Intervenções: tabela de eventos (`PDV_INTERVENCAO`: motivo, terminal, operador liberador, tempos) para auditoria
  e para o BI medir quanto o autoatendimento precisa de ajuda.
- Estação de supervisão: tela no próprio PDV (rede local) ou no mobile do gerente (via BFF + push).

## 5. Roadmap sugerido (parallelizável)

| Fase | Entrega | Depende de |
|---|---|---|
| M1 | `mobile-bff-service` + PWA: painel do dia, financeiro, estoque (somente leitura) | BI/financeiro/estoque existentes |
| M2 | Motor de alertas + push + central de alertas | M1 |
| M3 | Insights: sugestão de compra, estoque parado, anomalias | M2 (usa alertas) |
| A1 | Modo quiosque no `cactus-pdv` + flag idade/peso no cadastro + sincronização | TEF (feito em simulador; **real depende de homologação**) |
| A2 | Estação de supervisão e `PDV_INTERVENCAO` | A1 |
| A3 | Recebíveis cartão/PIX no ERP (contrato do `TEF.md`) | TEF |
| A4 | Scan & Go no celular (canal loja física na loja virtual) | A1–A3, antifraude |
| M4 | Fluxo de caixa projetado, previsão de demanda, "Pergunte ao ERP" | M3 |

M1 e A1 podem andar **em paralelo** (frentes e repositórios diferentes).

## M1 — entregue (2026-12-14)

PWA em `cactus-erp-web`, rota `/m` (fora do layout do ERP), só leitura: **Hoje** (faturamento do BI × ontem × semana
passada, vendas, ticket), **Financeiro** (saldo, vencidos/hoje/7 dias a receber e a pagar) e **Estoque** (saldo por
depósito pela busca do nome). Cada aba aparece conforme a authority; o login volta para `/m`; atalho no manifest e no
menu do usuário. **Sem `mobile-bff-service`**: cada aba faz 1–2 chamadas aos serviços existentes, um serviço novo não
se paga ainda (rever se entrar agregação pesada ou push). Validado em Edge headless a 390px com os serviços reais.

Ficou de fora: fluxo projetado, valor do estoque e ruptura/mínimo, leitura de código de barras, push (M2), teste em
aparelho físico (exige HTTPS para instalar).

## M2/M3, primeira fatia — entregue (2026-12-14)

- `controle-estoque-service`: `GET /api/v1/insights/reposicao` (consumo líquido dos últimos 60 dias ÷ 60; entra quem
  dura até prazo + 7 dias; sugere comprar para prazo + cobertura) e `/insights/estoque-parado` (com saldo, já movimentado
  antes do período e sem saída nele). Por empresa, somando depósitos, sob demanda, sem tabela nova.
- ERP web: Estoque > "Reposição e parados". Celular: aba **Alertas** (a pagar vencido/hoje, produtos acabando, a
  receber vencido, estoque parado), regras fixas calculadas na hora.
- Limites: não considera sazonalidade, pedido de compra em aberto nem prazo por fornecedor; histórico curto subestima
  o consumo de produto novo. Falta do M2: notificação persistida/push, limiares configuráveis, NF-e rejeitada e
  sincronização parada nos alertas. Falta do M3: anomalias.

## A1 (quiosque), primeira fatia — entregue (2026-12-14)

`cactus-pdv` com `CACTUS_PDV_QUIOSQUE=true`: depois do login com caixa aberto, a venda vira a tela de autoatendimento
(tela cheia). Cliente passa os produtos (inclusive etiqueta de balança e item pesado na balança do terminal) e paga o
total com crédito à vista, débito ou PIX via TEF; emite NFC-e e imprime. Remover item, cancelar compra, sair e vender
subgrupo restrito (`CACTUS_PDV_QUIOSQUE_SUBGRUPOS_RESTRITOS`, ids) pedem gerente/supervisor. Sem mudança de schema.

Verificado: testes das regras, contexto Spring no schema de teste e render do FXML. **Não exercitado** em terminal real,
com leitor, balança, impressora ou TEF. Falta: flag de idade no cadastro do ERP (hoje é lista de subgrupos), CPF na
nota, tempo de inatividade, parcelamento, aviso ao atendente e a estação de supervisão (A2).

## 6. Decisões pendentes (do usuário)
1. **Mobile**: PWA primeiro (recomendado) ou app nativo desde já?
2. **Autoatendimento**: começar pelo **quiosque** (recomendado, reaproveita PDV/TEF) ou pelo **Scan & Go** (menos hardware, mais risco de perda)?
3. **IA generativa** ("Pergunte ao ERP"): aceitar enviar dados agregados a um provedor externo (com opt-in por empresa), ou manter 100% local/determinístico?
4. **Hardware-alvo do quiosque**: terminal touch próprio, tablet ou PC com leitor? Há balança integrada? (define o escopo de A1.)
5. **Provedor de TEF/PIX** para o quiosque: SiTef, PayGo ou outro? Sem essa escolha a integração real não começa.

## 7. Riscos
- TEF real, certificação e PIN pad não exercitados (ver `cactus-pdv/TEF.md`); autoatendimento herda esse bloqueio.
- Perda por furto no Scan & Go: exige antifraude e política de conferência antes de expor ao público.
- Dados do cliente em IA externa: LGPD/contrato.
- Push exige HTTPS e, no iOS, o PWA instalado na tela inicial.
- Mensageria: o `financeiro-service` tenta conectar a um RabbitMQ em `localhost:5672` que não existe neste ambiente
  (loga erro a cada 5 s, mas o serviço sobe). Se alertas/eventos usarem broker, definir a infra antes — ou remover a dependência ociosa.

## Reposição desconta pedidos em aberto (2026-12-14)

`GET /api/v1/pedidos/pendentes?empresaId` (gestão de compras) devolve o que falta receber por produto, em unidade de
estoque, de pedidos aguardando aprovação, enviados ou parciais. A tela e o painel do celular descontam isso da
sugestão no navegador (`pedidosPendentes.ts`); sem o serviço ou sem `COMPRAS_CONSULTAR`, nada é descontado.

## Alertas de NF-e e sincronização (2026-12-14)

Aba Alertas: NF-e `REJEITADA` dos últimos 7 dias (`GET /notas-fiscais?situacao&empresaId`), registros do PDV em `ERRO`
e registros `RECEBIDO` há mais de 1 hora (fila parada). Os de sincronização não são filtrados por empresa.

## Quiosque: CPF na nota e inatividade (2026-12-14)

CPF validado pelos dígitos, gravado em `CPF_CNPJ_CLIENTE` do cupom (vai na NFC-e e no cupom impresso). Compra
parada é cancelada sem gerente, com aviso 30 s antes e registro no histórico. Não exercitado em terminal físico.

## Limiares dos alertas (2026-12-14)

Prazo do fornecedor e dias de estoque parado são ajustáveis na aba Alertas e guardados no aparelho (`limiares.ts`),
não no usuário. Conferido no celular simulado.

## Prazo de entrega observado (2026-12-14)

`GET /api/v1/pedidos/prazos?empresaId`: média, por produto, dos dias entre a data do pedido e o primeiro recebimento
(último ano, só pedidos de entrega única). A tela consulta a reposição com o maior prazo e refaz o cálculo por produto
no navegador (`aplicarPrazos`); sem histórico vale o prazo informado.

## M2 restante — escopo adotado por padrão (2026-12-16)

Sem resposta do usuário, valem estes padrões (CLAUDE.md, "Ritmo de trabalho"); revisar se algo mudar:
- **Serviço novo `mobile-bff-service`** (porta 8095, sem prefixo `cactus-`), só quando o push for implementado; antes disso os alertas continuam calculados no navegador.
- **Coleta**: job `@TarefaUnica` a cada 5 min, por empresa, chamando os mesmos endpoints que `useAlertas.ts` já usa (sem regra duplicada de negócio: reaproveitar os endpoints de insights/anomalias dos serviços donos).
- **Histórico**: tabela `alerta_historico` (empresa, tipo, chave de deduplicação, mensagem, primeira/última ocorrência, lido_por), índice por empresa + data; retenção de 90 dias.
- **Push**: Web Push com chaves VAPID em variável de ambiente (`CACTUS_MOBILE_VAPID_*`), assinatura por usuário + empresa; só funciona com HTTPS e, no iOS, PWA instalado.
- **Pré-requisitos externos**: HTTPS no servidor real e geração das chaves VAPID. Sem eles a parte de push fica parada; o histórico no servidor pode andar antes.

## M2 — histórico de alertas no servidor, entregue (2026-12-16)

`mobile-bff-service` (porta 8095, schema `cactus_mobile`, usuário `cactus_mobile_app`): `POST /api/v1/alertas/sincronizar`,
`GET /api/v1/alertas` (paginado; `tipo`, `incluirResolvidos`) e `PATCH /api/v1/alertas/{id}/leitura`. Tabelas
`alerta_historico` (único por empresa+tipo+chave; `resolvido_em` quando some; reaberto e com leituras zeradas se
reaparecer) e `alerta_leitura` (por usuário). Retenção de 90 dias por job `@TarefaUnica` às 03:15
(`CACTUS_MOBILE_RETENCAO_DIAS`). Empresa e usuário vêm só do token (422 sem eles; outra empresa não enxerga nem marca).

**Desvio do padrão registrado acima**: em vez de um coletor chamando os serviços, o **ERP web envia** o que o usuário
está vendo (`useSincronizarHistorico`, a cada mudança, a partir do sino do cabeçalho). Motivo: os endpoints de alerta
(estoque, financeiro, fiscal, vendas, sincronização) exigem authority de usuário e o token de serviço (`internal`) não
as tem; um coletor exigiria abrir esses endpoints para o serviço em cinco lugares. Só resolve o tipo que o usuário
pode ver e consultou com sucesso (`tiposAvaliados`). Consequências: o histórico só é alimentado enquanto alguém usa o
ERP com o sino carregado, e limiares configurados por usuário podem divergir entre quem sincroniza. **Push com o
sistema fechado continua pendente** e é o que exigiria o coletor no servidor (mais HTTPS e VAPID).

Verificado: 5 testes de integração com MySQL real (ciclo novo/resolvido/reaberto, isolamento por empresa, leitura por
usuário, retenção, token sem empresa), 3 testes do montador no web, `tsc`/`oxlint`/build. Não visto ao vivo no navegador.
Instalação: `deploy/` já inclui o serviço (compose, Caddy, `mysql-init.sh`, `VITE_MOBILE_API_URL`); em máquina que já
tem MySQL provisionado, rodar o bloco `cactus_mobile` do `provisionamento-mysql-local.sql`.

## M2 — push com o sistema fechado, entregue em código (2026-12-16)

`mobile-bff-service` ganhou Web Push sem biblioteca externa: `WebPushCriptografia` (RFC 8291, `aes128gcm`, HKDF e
AES-GCM do JDK), `VapidJwt` (RFC 8292, ES256) e `WebPushEnvio` (HTTP direto ao serviço de push; 404/410 apaga a
assinatura). Tabela `push_assinatura` (V2), endpoints `GET /api/v1/push/chave-publica`, `POST`/`DELETE
/api/v1/push/assinaturas`. Gatilho: ao sincronizar, alerta **grave novo ou reaberto** avisa, depois do commit e em
segundo plano, os outros aparelhos da empresa (não o usuário que sincronizou). Web: `public/sw.js` (push e clique),
`features/mobile/push.ts` e um interruptor em "Alertas".
- Verificado: os dois valores derivados (CEK e nonce) batem com o exemplo do Apêndice A da RFC 8291; o corpo decifra;
  teste de integração com um "serviço de push" local confere cabeçalho `vapid t=…, k=…` (assinatura ES256 válida),
  `Content-Encoding: aes128gcm`, exclusão do remetente, isolamento por empresa, não repetir aviso e remoção em 410.
- **Não verificado**: entrega por um serviço de push real (FCM/Mozilla/Apple) e exibição no aparelho; isso exige HTTPS e
  o par VAPID (`deploy/gerar-vapid.sh`, instruções em `deploy/README.md`). O push só dispara quando alguém com o ERP
  aberto sincroniza o alerta (limite herdado do desenho "o ERP envia"); um coletor no servidor segue pendente.

## INO-01 — coletor de alertas no servidor (2026-12-24)

`coletor/ColetorAlertas` (job `@TarefaUnica`, a cada 5 min, desligado por padrão) lê fiscal, financeiro e estoque com o
client `mobile-bff-service` (só `*_CONSULTAR`) para as empresas com aparelho inscrito ou histórico, usando as mesmas
chaves do web. Alerta resolvido que volta em menos de 6 h não repete o push; o texto do push é genérico por tipo.
