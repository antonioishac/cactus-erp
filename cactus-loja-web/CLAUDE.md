# cactus-loja-web — storefront (vitrine) da Loja Virtual

Next.js (App Router, Server Components) que o comprador final acessa. Consome só a API pública
`/api/v1/vitrine/{subdominio}` do `loja-virtual-service` (porta 8092, sem token). Decisão de 2026-12-13: storefront em
Next.js dentro do monorepo (ver `docs/claude/ecommerce-roadmap.md`, fase E4).

## Estado (2026-12-20)
- Storefront reescrito no nível de marketplace (ver `docs/claude/ecommerce-roadmap.md`, seção "Storefront v2"): design system em
  `src/app/globals.css`, componentes em `src/components/`, rotas de apoio em `src/app/api/` (sugestões, frete, CEP, pagamento).
- Páginas: home, `/produtos` (filtros na URL), `/produtos/[id]`, `/carrinho`, `/checkout` (4 etapas), `/pedido` (PIX/boleto/cartão),
  `/favoritos`, `/meus-pedidos`, `/entrar`. Next 16.5.1 / React 19; `npm run typecheck` e `npm run build` ok.
- Validado ao vivo (Playwright/Edge, 1440/1024/390 px) contra o `loja-virtual-service` com a loja `cactus-tech`.
- Todas as rotas são dinâmicas (`force-dynamic`): o build não precisa da API no ar.
- `.env.local`: `LOJA_API_URL`, `LOJA_SUBDOMINIO`, `LOJA_PAGAMENTO_DEMO=1` (botão "já paguei" só na demo).

## Carrinho e checkout (como funciona)
- Tudo no servidor (Server Actions em `src/lib/acoes.ts`, cliente em `src/lib/carrinho.ts`); funciona sem JavaScript.
- Token do carrinho em cookie `httpOnly`/`SameSite=Lax`; depois de finalizar, passa para o cookie `pedido` (30 dias).
  Em produção o cookie é `Secure` (exige https; `LOJA_COOKIE_INSEGURO=1` só para testar o build em http local).
- Avisos de erro vêm do `detail` da API por um cookie curto (não pela URL).
- Um erro na finalização mantém o que foi digitado (cookie `rascunho`, httpOnly, 10 min, apagado ao concluir).
- Conta do comprador sem senha: `/entrar` envia link de uso único (30 min); `/meus-pedidos` mostra o histórico
  (sessão de 30 dias em cookie httpOnly). Em produção definir `CACTUS_LOJA_VITRINE_URL` e SMTP.

## Qualidade (SEO, desempenho, a11y, testes)
- SEO: metadata por página, `canonical`, Open Graph, JSON-LD (Product + BreadcrumbList com URL absoluta), `sitemap.xml`, `robots.txt`; busca/filtros/páginas levam `noindex`.
- PWA básico: `src/app/manifest.ts` (nome/cores/favicon da loja) e ícones PNG gerados em `/icones/[tam]`.
- Imagens via `next/image` (otimizador AVIF/WebP, `images.localPatterns`); fontes sem `preload` (`src/lib/fontes.ts`).
- Testes: `npm test` (Vitest, `tests/unit`), `npm run test:e2e` (Playwright em Edge, `tests/e2e`; alvo `E2E_URL`, padrão `http://localhost:3100`) e `npm run lighthouse`.
- Build de produção ao lado do dev server: `NEXT_DIST_DIR=.next-prod npx next build && NEXT_DIST_DIR=.next-prod LOJA_COOKIE_INSEGURO=1 npx next start -p 3100`.

## Rodar
```
cp .env.example .env.local     # LOJA_API_URL e LOJA_SUBDOMINIO (uma loja por site)
npm install && npm run typecheck && npm run dev   # http://localhost:3000
```

## Próximos passos
1. Testar em celular físico e criar testes automatizados de front.
2. Domínio próprio de cada lojista (hoje só subdomínio de `LOJA_DOMINIO_BASE`).
   Já feito: multi-loja por host (`src/lib/loja-do-host.ts`), metadados por produto, `sitemap.xml`, `robots.txt`.
3. Para vender de verdade: gateway (Mercado Pago, adaptador pronto e desligado), frete (Melhor Envio, idem) e SMTP.

## White label (2026-12-20)
- Tema por loja: `src/lib/tema-loja.ts` (`temaLoja()`, `normalizarTema`) consome `GET /vitrine/{sub}/tema`; sem o endpoint cai em
  `/personalizacao`. `tema-demo.ts`/`LOJA_TEMA_DEMO` foram removidos (o `/tema` real cobre); os temas das 3 lojas da massa vêm de
  `tools/massa-demo/loja_temas.py`. `origemPublica()` usa o domínio próprio da API (canonical/sitemap/robots) e cai no host da requisição.
  O normalizador já entende os enums do backend (`EstiloBotao`, `EstiloCard`, `ModoTema`, `Densidade`, `homeSecoes` CSV, `menus` por posição);
  ao sair o contrato real, ajustar só `normalizarTema`.
- CSS: `cssDoTema` (`src/lib/tema.ts`) injeta variáveis no `<head>` (contraste AA em marca/secundária/destaque; fundo/texto próprios só com AA).
  Fontes: conjunto fechado em `src/lib/fontes.ts` (next/font exige família conhecida no build).
- Home por seções na ordem do tema (`banners, beneficios, categorias, destaques, promocoes, marcas`); `/p/[slug]` (texto puro) e menus no cabeçalho/rodapé;
  logo claro/escuro (`/logo?m=escuro`), `/favicon-loja`, GA/GTM/Pixel em `components/Rastreio.tsx` (ids validados por formato, respeita DNT).
- Loja por host: domínio próprio (`LOJA_DOMINIOS="host=sub"` ou `GET /vitrine/dominio/{host}` → `{subdominio}`), subdomínio de `LOJA_DOMINIO_BASE`, senão `LOJA_SUBDOMINIO`.
  Teste local: `LOJA_DOMINIO_BASE=localhost` e abrir `boutique-maria.localhost:3000`.
- `CartaoProduto` (async, busca parcelas) agora está em `CartaoProdutoLoja.tsx`; `CartaoProdutoVista` é pura (usada no client `ProdutosSalvos`).

## Segurança de host e cabeçalhos (2026-12-22)
- `next.config.mjs` envia CSP (funcional: `'unsafe-inline'` até migrar para nonce; GA/GTM/Pixel liberados), `X-Frame-Options: DENY`, `frame-ancestors 'none'`, nosniff, Referrer-Policy e Permissions-Policy mínima.
- `loja-do-host.ts`/`host-loja.ts`: `x-forwarded-host` só vale com `LOJA_CONFIAR_PROXY=1` (atrás do Caddy) ou quando aponta para loja conhecida
  (subdomínio de `LOJA_DOMINIO_BASE` ou `LOJA_DOMINIOS`; é o caso das Server Actions, que chegam com Host localhost). Senão usa `Host`.
  Consulta de domínio próprio à API: cache LRU de 500 hosts, positivo 60 s, negativo 15 s (5 s se a API falhar).
- Rotas `/logo`, `/imagens`, `/banner`, `/favicon-loja`, `/icones`: sem `?l=` respondem `private` + `Vary: Host, X-Forwarded-Host`; com `?l=` seguem `public`.
