# cactus-loja-web — storefront (vitrine) da Loja Virtual

Next.js (App Router, Server Components) que o comprador final acessa. Consome só a API pública
`/api/v1/vitrine/{subdominio}` do `loja-virtual-service` (porta 8092, sem token). Decisão de 2026-12-13: storefront em
Next.js dentro do monorepo (ver `docs/claude/ecommerce-roadmap.md`, fase E4).

## Estado (2026-12-13)
- Escrito à mão (o scaffold `create-next-app` e o `npm install` foram bloqueados pelo classificador de permissões).
- **Nunca foi instalado, compilado nem rodado.** Versões em `package.json` não foram conferidas contra o registro.
- Telas: home (categorias, busca, paginação) e detalhe do produto com variantes. Sem carrinho/checkout ainda
  (o `loja-virtual-service` já tem `/api/v1/carrinhos/**` público).

## Rodar
```
cp .env.example .env.local     # LOJA_API_URL e LOJA_SUBDOMINIO (uma loja por site)
npm install && npm run typecheck && npm run dev   # http://localhost:3000
```

## Próximos passos
1. Instalar, `typecheck`, `build`, validar ao vivo contra o `loja-virtual-service` com uma loja semeada.
2. Carrinho (token anônimo em cookie) e checkout (`finalizar-compra`).
3. Multi-loja por domínio/subdomínio (hoje fixo por `LOJA_SUBDOMINIO`), tema white label, SEO.
4. Depende de E1-E3 (pagamento, frete, notificações) para vender de verdade.
