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
- [ ] APP-04 Complementos/opções (backend + telas admin + app).
- [ ] APP-05 Horário de funcionamento e loja aberta/fechada.
- [ ] APP-06 Retirada, taxa por bairro, pedido mínimo, tempo estimado.
- [ ] APP-07 Situações de delivery e painel de pedidos do lojista.
- [ ] APP-08 Cartão no app (SDK/tokenização do gateway) e pagamento na entrega.
- [ ] APP-09 Push de status e de promoções (Firebase).
- [ ] APP-10 Pedido → Venda no ERP (depende da decisão NFC-e × NF-e, ver BACKLOG/E0) e cliente no CRM
  (depende da base legal LGPD). Estoque e financeiro já saem pelo modo canal.
- [ ] APP-11 Publicação: ícones, política de privacidade, exclusão de conta dentro do app (exigência das duas
  lojas), build assinado, fichas das lojas.
- [ ] APP-12 (depois) Marketplace com várias lojas, entregadores e rastreio no mapa.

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
