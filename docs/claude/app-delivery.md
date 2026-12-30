# App de delivery (Flutter, Android e iOS): especificação (2026-12-28)

Pedido do usuário: app nas lojas (Play Store e App Store) para o delivery de qualquer ramo (pizzaria,
hamburgueria, material de construção, mercado etc.), com pagamento integrado, pedido chegando no ERP,
gestão de clientes, pedidos, promoções, catálogo e pagamentos.

## Decisão de arquitetura
- O app NÃO tem backend próprio: é mais um canal da `loja-virtual-service` (a mesma da `cactus-loja-web`).
  Catálogo, carrinho, cupom, pagamento, conta do cliente, pedidos, avaliações e devoluções já existem lá.
- Código em `cactus-app-delivery/` (Flutter, um código só para Android e iOS).
- White label: **um app por lojista** (nome, ícone, cores, subdomínio definidos no build com `--dart-define`).
  A Apple rejeita apps de modelo publicados em massa por uma conta só (diretriz 4.2.6): cada lojista publica
  na própria conta de desenvolvedor. Um "marketplace Cactus" com várias lojas fica como evolução (APP-12).
- Pagamento sempre via `GatewayPagamento` existente (simulador; Mercado Pago quando houver credencial).
  O app nunca recebe número de cartão no nosso backend: usa token do gateway.

## O que já existe e será reaproveitado (`/api/v1/vitrine/{subdominio}/...`)
Vitrine, categorias, produtos, facetas, promoções, imagens, logo, tema; carrinho por token, frete por
faixa de CEP, cupom, finalizar compra, acompanhamento; PIX/cartão/boleto, QR code; acesso do cliente sem
senha (código por e-mail), meus pedidos, meus dados, avaliação, devolução.

## Lacunas para delivery (backend)
1. **Complementos/opções** do produto: grupos (ex.: "Borda", "Adicionais", "Tamanho") com mínimo/máximo de
   escolhas, preço por opção e regra de preço do grupo (SOMA ou MAIOR, para pizza meio a meio).
   Preço sempre recalculado no servidor.
2. **Horário de funcionamento** por dia da semana (mais de um turno), "fechar agora" manual e bloqueio de
   finalização com a loja fechada.
3. **Modos de entrega**: ENTREGA ou RETIRADA; taxa por bairro (além da faixa de CEP), pedido mínimo e
   tempo estimado.
4. **Situações de delivery**: EM_PREPARO, PRONTO, SAIU_PARA_ENTREGA sem quebrar o fluxo atual da web
   (mapear sobre EM_SEPARACAO/ENVIADO ou acrescentar, decidir pelo menor impacto).
5. **Painel de pedidos do lojista** em tempo quase real (tela no `cactus-erp-web`), com aviso sonoro.
6. **Push** (Firebase): depende de projeto Firebase do lojista/Cactus.

## Telas do app
Abertura (tema da loja, aberto/fechado) → Início (banners, promoções, categorias) → Busca/categoria →
Produto (fotos, opções, observação, quantidade) → Carrinho (cupom, entrega/retirada, taxa) → Identificação
(e-mail + código) → Endereço → Pagamento (PIX com QR e copia-e-cola, cartão, na entrega quando a loja
permitir) → Acompanhamento → Meus pedidos (repetir pedido) → Perfil.

## Backlog
- [x] APP-01 Projeto Flutter, tema white label, cliente HTTP, catálogo e promoções.
- [x] APP-02 Carrinho, cupom, frete, identificação, checkout e pagamento PIX.
- [x] APP-03 Meus pedidos, acompanhamento, repetir pedido, perfil.
- [ ] APP-04 Complementos/opções (backend + telas admin + app). **Backend e admin prontos (2026-12-28)**; falta o app (e a loja web, que não envia opções: produto com grupo obrigatório só vende pelo app).
- [ ] APP-05 Horário de funcionamento e loja aberta/fechada. **Backend e admin prontos (2026-12-28)**; falta o app.
- [ ] APP-06 Retirada, taxa por bairro, pedido mínimo, tempo estimado. **Backend e admin prontos (2026-12-28)**; falta o app.
- [x] APP-07 Situações de delivery e painel de pedidos do lojista (falta só o app exibir a `etapa`).
- [ ] APP-08 Cartão no app (SDK/tokenização do gateway) e pagamento na entrega. **Na entrega pronto (2026-12-28)**; falta o cartão no app (depende do gateway real).
- [ ] APP-09 Push de status e de promoções (Firebase).
- [ ] APP-10 Pedido → Venda no ERP (depende da decisão NFC-e × NF-e, ver BACKLOG/E0) e cliente no CRM
  (depende da base legal LGPD). Estoque e financeiro já saem pelo modo canal.
- [ ] APP-11 Publicação: ícones, política de privacidade, exclusão de conta dentro do app (exigência das duas
  lojas), build assinado, fichas das lojas.
- [ ] APP-12 (depois) Marketplace com várias lojas, entregadores e rastreio no mapa.
  - [x] Entregadores (2026-12-28): cadastro por loja, atribuição no detalhe do pedido, página `/entregador/:token` do
    ERP web (link revogável, 24 h por padrão, só os pedidos dele), código de 4 dígitos do cliente (5 tentativas),
    comanda de impressão e acerto (taxa de entrega x dinheiro recebido; a taxa paga é o frete do pedido).
  - [ ] Faltam marketplace e rastreio no mapa.

## Contratos novos (APP-04 e APP-05)

`GET /api/v1/vitrine/{subdominio}/produtos/{id}/opcoes` (público; `id` = produto, lista vazia = sem opções):
```json
[{"id":1,"nome":"Sabores","minEscolhas":1,"maxEscolhas":2,"regraPreco":"MAIOR",
  "opcoes":[{"id":10,"nome":"Calabresa","preco":0,"ativa":true}]}]
```
`preco` é acréscimo ao preço da variante. `SOMA` soma as escolhidas; `MAIOR` cobra só a mais cara do grupo.
Cada opção pode ser escolhida uma vez.

`POST /api/v1/carrinhos/{token}/itens` ganhou `opcoes` (ids) e `observacao` (até 200), ambos opcionais:
```json
{"varianteProdutoLojaId":5,"quantidade":1,"opcoes":[10,21],"observacao":"sem cebola"}
```
Cada chamada cria um item novo. `precoUnitario` já vem com o acréscimo, calculado no servidor. Itens de carrinho,
de pedido e de `meus-pedidos` trazem `"opcoes":[{"opcaoId":10,"grupo":"Sabores","nome":"Calabresa","preco":0}]`
(lista vazia sem opções) e `"observacao"` (pode ser null). Erros 422: opção inválida ou repetida; quantidade fora
do mínimo/máximo do grupo.

`GET /api/v1/vitrine/{subdominio}` ganhou:
```json
{"aberta":false,"horarios":[{"diaSemana":1,"abre":"18:00:00","fecha":"02:00:00"}],"proximaAbertura":"2026-12-28T18:00:00"}
```
`diaSemana` 1 = segunda ... 7 = domingo; `fecha <= abre` vira a madrugada; `horarios` vazio = sem horário (aberta,
salvo "fechar agora"). `proximaAbertura` é null quando aberta ou em "fechar agora". Fuso: `loja.horario.fuso`
(padrão America/Sao_Paulo). Com a loja fechada o carrinho funciona, mas `finalizar-compra` responde 422.

Painel: `GET|PUT /api/v1/produtos-loja/{id}/opcoes` (mesma lista acima; sem `id` = novo) e
`GET|PUT /api/v1/lojas/{lojaId}/configuracao/horarios` (`{"fechadaAgora":false,"turnos":[...]}`).

## Contratos novos (APP-06 e APP-07)

`GET|PUT /api/v1/lojas/{lojaId}/configuracao/entrega` (painel; PUT substitui tudo, escrita só ADMINISTRADOR):
```json
{"pedidoMinimo":30,"tempoEntregaMin":40,"tempoRetiradaMin":20,"somenteBairro":true,
 "bairros":[{"bairro":"Centro","taxa":5,"tempoMinutos":30}]}
```
`GET /api/v1/vitrine/{subdominio}` ganhou `entrega` (mesmo formato; nulos e lista vazia sem configuração) e `retiradaAtiva`.

Cotação: `GET /api/v1/carrinhos/{token}/frete?cep&cupom&bairro` e `POST` da cotação da vitrine (campo `bairro`). Bairro
cadastrado (comparado sem acento/caixa) devolve a opção `ENTREGA_BAIRRO`; no checkout enviar `servicoFrete":"ENTREGA_BAIRRO"`
com `bairroEntrega`. A taxa é sempre a do servidor; frete grátis (valor/cupom) também vale para ela. Com `somenteBairro`
(e bairros cadastrados) não há opções por CEP, o `cep` é opcional e `servicoFrete` é obrigatório no checkout.
Retirada continua sendo `RETIRADA_NA_LOJA` (ligada em `/configuracao`). O pedido mínimo vale sobre o subtotal dos itens,
antes de cupom, também na retirada. Erros 422: abaixo do mínimo; entrega não escolhida; bairro não atendido.

Pedido (`PedidoResponse`, `acompanhamento`, `meus-pedidos`) ganhou `tempoEstimadoMin` (pode ser null) e `etapa`
(null, `EM_PREPARO`, `PRONTO`, `SAIU_PARA_ENTREGA`). `situacao` não ganhou valores: preparo e pronto ficam em
`EM_SEPARACAO`; saiu para entrega fica em `ENVIADO`.

`POST /api/v1/pedidos/{id}/etapa` `{"etapa":"EM_PREPARO"}`: aceito em `PAGO` ou `EM_SEPARACAO` (409 fora disso, e em
saiu para entrega de pedido de retirada). Retirada `PRONTO` aceita `marcar-entregue` direto. `GET /api/v1/pedidos/quadro`
ganhou `etapa`, `retirada` e `tempoEstimadoMin` nos cartões; a tela consulta a cada 10 s, com aviso sonoro opcional.

## Depende do usuário
Conta Google Play Console e Apple Developer (pagas); **um Mac** (ou serviço de build na nuvem) para gerar o
iOS; aceitar as licenças do Android SDK (`flutter doctor --android-licenses`); credenciais Mercado Pago;
projeto Firebase; servidor público com HTTPS (o app não fala com `localhost` do seu computador fora da rede
de desenvolvimento); política de privacidade e termos.

## Entrega APP-01..03 (2026-12-28)
Código em `cactus-app-delivery/`; `flutter analyze` e `flutter test` passam. Ainda não rodou em emulador/aparelho (licenças do
Android e Mac pendentes) nem contra o serviço real. Só PIX. Lacunas de backend: `meus-pedidos` não devolve a variante (repetir
pedido só é automático com produto de variante única) e o acesso do cliente é por link no e-mail, que o app pede para colar
(falta código curto ou deep link).

## Pagamento na entrega (APP-08, parte)
Ligado por loja (`naEntregaAtivo` em `/lojas/{id}/config-pagamento`, padrão desligado; a vitrine expõe `pagamentoNaEntrega`).
`finalizar-compra` aceita `formaPagamento` `DINHEIRO` (com `trocoPara` opcional, não menor que o total) ou `MAQUININHA`: o pedido já
nasce `PAGO` (= liberado para preparo; baixa estoque e abre o título), sem `dataPagamento`, que é gravada em `marcar-entregue`. Pode ser
cancelado mesmo em `ENVIADO` (recusa na porta). Risco: o pedido sai sem garantia de pagamento, por isso é opção do lojista.

## Exclusão de conta (parte do APP-11)
Pronta no app (Perfil → Excluir minha conta) e no site (`/meus-pedidos` → Meus dados e privacidade; serve de URL de exclusão da Play).
`DELETE /vitrine/{sub}/minha-conta` anonimiza o cadastro, apaga avaliações e acessos e preserva os pedidos (obrigação fiscal);
recusa com pedido ou devolução em andamento. Ambos limpam os tokens locais.

## Push de status sem login (parte do APP-09)
`POST /vitrine/{sub}/push/dispositivos/{id}/pedidos` `{"token":"<push>","carrinhoToken":"..."}` (204): o aparelho passa a receber o
status daquele pedido. O app chama ao finalizar e a cada registro (último pedido). Sair, trocar de dono ou excluir a conta desfaz.
O aviso "Pedido recebido" sai antes do vínculo e só chega a quem está logado. Envio real depende do Firebase (PUSH-5).

## Preparação para publicação (APP-11, parte)
`cactus-app-delivery/tool/loja.py` + `lojas/<slug>.json` (nome, ids, subdomínio, URL, cores, logo) geram ícones, splash e o build;
assinatura Android por `android/key.<slug>.properties` (fora do git). Guia, fichas e modelos (rascunho jurídico) em `publicacao/`.
Ainda não validado: build Android/iOS de verdade (licenças do SDK e Mac). Pendem contas de loja e revisão jurídica.

## Login por código, repetir pedido e entregador (2026-12-28)
- O e-mail de acesso leva o link (web, 30 min) e um código de 6 dígitos (app, 10 min, 5 tentativas; só o do último pedido vale).
  `POST /vitrine/{sub}/acesso/codigo` `{"email","codigo"}` -> `{"sessao"}`; erro 422 igual para conta inexistente.
- `meus-pedidos`: itens com `varianteId` (além de `opcoes` e `observacao`) e pedido com `entregador` (nome, pode ser null).
  O app repete a mesma variante com opções e observação.

## Conferência em build web (2026-12-30)
Fluxos percorridos num build web temporário (pasta `web` fora do repositório) contra o serviço local: cardápio, produto, carrinho, checkout, PIX, acompanhamento; conta, pedidos, vantagens e combo com respostas simuladas. Emulador/aparelho continua pendente.
