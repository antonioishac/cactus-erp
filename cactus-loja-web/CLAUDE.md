# cactus-loja-web — storefront (vitrine) da Loja Virtual

Next.js (App Router, Server Components) que o comprador final acessa. Consome só a API pública
`/api/v1/vitrine/{subdominio}` do `loja-virtual-service` (porta 8092, sem token). Decisão de 2026-12-13: storefront em
Next.js dentro do monorepo (ver `docs/claude/ecommerce-roadmap.md`, fase E4).

## Estado (2026-12-14)
- Next 16.5.1 / React 19; `npm install`, `typecheck` e `build` ok; `npm audit` sem vulnerabilidades.
- Validada ao vivo contra o `loja-virtual-service` com loja semeada: home, categorias, busca, detalhe com variantes e
  preço promocional, indisponível, 404 e API fora (tela de erro). Capturas em desktop no Edge headless; largura de
  celular real (< 500px) não foi vista.
- Todas as rotas são dinâmicas (`force-dynamic`): o build não precisa da API no ar.
- Telas: home, produto, `/carrinho`, `/checkout` e `/pedido` (acompanhamento). Fluxo de compra validado ao vivo
  (19 verificações: somar item, limite de estoque, cupom inválido, retirada e entrega com endereço, reserva de
  estoque, cobrança não duplicada, rastreio). Gateway e frete usados são os locais (simulados).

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
1. Imagens de produto (o catálogo ainda não tem).
2. Domínio próprio de cada lojista (hoje só subdomínio de `LOJA_DOMINIO_BASE`).
   Já feito: multi-loja por host (`src/lib/loja-do-host.ts`), metadados por produto, `sitemap.xml`, `robots.txt`.
3. Para vender de verdade: gateway (Mercado Pago, adaptador pronto e desligado), frete (Melhor Envio, idem) e SMTP.
