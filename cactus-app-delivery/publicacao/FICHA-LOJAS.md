# Fichas das lojas (preencher por lojista; conferir limites no console)

| Campo | Limite | Modelo |
|---|---|---|
| Nome (Play e App Store) | 30 | {Nome da loja} |
| Play: descrição curta | 80 | Peça na {Loja} e acompanhe seu pedido pelo celular. |
| App Store: subtítulo | 30 | Delivery direto da loja |
| App Store: palavras-chave | 100 | delivery,{ramo},pedido,{cidade},promoção (sem marcas de terceiros) |
| Descrição | 4000 | texto abaixo |
| Categoria | — | Comer e beber (alimentos) ou Compras (demais ramos) |
| Contato | — | e-mail de suporte, site, URL da política de privacidade |

**Descrição**
> Peça na {Loja} direto pelo app. Veja o cardápio/catálogo e as promoções, use cupons, escolha entrega ou
> retirada{, pague com PIX ou na entrega} e acompanhe o pedido. Atendemos {região}.

Cite só o que a loja realmente oferece.

**Imagens**: `tool/loja.py build` gera em `build/loja/<slug>/` o ícone 512 e o destaque 1024×500 da Play e o ícone
1024 da App Store. Capturas de tela: tirar do app real do lojista, nos tamanhos pedidos por cada console
(iPhone e, como o app declara suporte, também iPad; Android telefone).

**Declaração de dados (Play e App Store)**: nome, e-mail, telefone, endereço, CPF (se pedido), histórico de compras;
identificador do aparelho se o push estiver ligado. Finalidade: funcionamento do app; ligados à identidade; sem rastreamento;
criptografados em trânsito; exclusão disponível.
