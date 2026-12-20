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
