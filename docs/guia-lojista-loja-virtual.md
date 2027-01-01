# Guia do lojista: Loja Virtual

Este guia mostra como configurar a sua loja virtual pelo painel do Cactus ERP, do jeito que as telas existem hoje.

> **Como ler este guia.** Os nomes dos menus são os da tela: **Loja Virtual → ...**. Onde aparecer o aviso **"configurado pela equipe de implantação"**, a configuração depende de contrato ou de ajuste técnico feito pela equipe que instalou o sistema para você (ver a seção 16). Você não consegue fazer isso sozinho pelo painel.

---

## 1. Antes de começar

- Entre no sistema com um usuário que tenha acesso à **Loja Virtual**. Quem só consulta vê as telas, mas não consegue salvar.
- Se você tem mais de uma loja, escolha a loja no seletor no topo da tela. Com uma loja só, ela é escolhida automaticamente.
- Cada alteração feita no painel aparece na vitrine (o site da loja) depois de salvar. O cache da vitrine pode demorar alguns instantes para atualizar.

---

## 2. Logo, favicon e imagem de compartilhamento

Caminho: **Loja Virtual → Aparência da loja → aba Marca**

| O que enviar | Onde aparece | Formato e limite |
|---|---|---|
| **Logo (fundo claro)** | Cabeçalho da vitrine quando o fundo é claro | Campo "Logo (fundo claro)" da aba Marca |
| **Logo para fundo escuro** | Cabeçalho quando o modo escuro está ativo | PNG, JPEG ou WebP, até 1 MB |
| **Favicon** | Ícone da aba do navegador | PNG ou WebP, até 256 KB (arquivo `.ico` não é aceito) |
| **Imagem de compartilhamento** | Imagem que aparece quando alguém compartilha o link da loja | PNG, JPEG ou WebP, até 2 MB |

Dicas:
- Envie a versão **escura** do logo se a sua loja usar modo escuro. Sem ela, um logo com cor escura pode ficar ilegível nesse modo.
- Use fundo transparente no PNG, para o logo se adaptar ao fundo.
- Para trocar um arquivo, envie outro no mesmo campo. Para remover, use a opção de remoção do próprio campo.

Os textos de marca (slogan, sobre a loja, redes sociais e texto do rodapé) ficam em **Loja Virtual → Marca e textos**, com uma prévia ao lado.

---

## 3. Cores, fonte e estilo dos botões

Caminho: **Loja Virtual → Aparência da loja**

A tela tem abas: **Marca, Cores, Estilo, Página inicial, Textos e região, CSS avançado**.

**Aba Cores** (cada cor tem um seletor):
- **Principal**: botões e links.
- **Secundária**: topo e rodapé.
- **Destaque**: ofertas.
- **Fundo (claro)** e **Texto (claro)**.
- **Fundo (escuro)** e **Texto (escuro)**.

**Aba Estilo:**
- **Fonte**: escolha da lista pronta (Inter, Roboto, Open Sans, Lato, Montserrat, Poppins, Nunito, Playfair Display, Lora, Merriweather, Raleway, Oswald, DM Sans, Work Sans, Source Sans 3, Rubik, Manrope e Sistema). Não é possível digitar outra fonte.
- **Arredondamento dos cantos (px)**: de 0 (quadrado) a 32.
- **Botões**: Arredondado, Quadrado ou Pílula.
- **Cartões de produto**: Plano, Borda ou Sombra.
- **Espaçamento**: Compacto, Confortável ou Espaçoso.
- **Modo**: Claro, Escuro ou Automático (segue a preferência do comprador).
- **Produtos por linha (desktop)**: de 2 a 6.

**Prévia ao vivo:** na coluna da direita, você vê a loja enquanto mexe nas opções. O botão **Claro / Escuro** da prévia mostra como fica em cada modo. A prévia não publica nada: só a alteração salva vai para a vitrine.

**Salvar:** use o botão de salvar no fim da tela. Ele publica o tema para a vitrine.

**Aba CSS avançado (para quem entende de CSS):** aceita até 5.000 caracteres. O sistema recusa comandos perigosos ou externos (como `@import`, `javascript:` e `url()` que não seja HTTPS). Se não souber CSS, deixe em branco.

---

## 4. Montar a página inicial (seções e banners)

### 4.1 Seções da home

Caminho: **Loja Virtual → Aparência da loja → aba Página inicial**

- A lista mostra as seções: **Banners, Benefícios, Categorias, Destaques, Promoções, Marcas e Newsletter**.
- Marque ou desmarque cada seção para mostrar ou ocultar.
- Use as setas **subir** e **descer** para mudar a ordem.
- Seção desmarcada não aparece na vitrine.

### 4.2 Banners da home

Caminho: **Loja Virtual → Banners da home**

Os banners ficam em duas posições:
- **Carrossel principal** (topo da home, em rotação).
- **Faixa promocional** (faixa de destaque).

Para cada banner:
- **Imagem**: JPEG, PNG ou WebP, até 3 MB. O recomendado é **1600 × 600 px**.
- **Título** (obrigatório, até 120 caracteres), **subtítulo**, **texto do botão** e **link do botão** (ex.: `/categoria/ofertas`).
- **Começa em** e **Termina em** (opcionais): o banner aparece só dentro desse período.
- **Ativo**: liga ou desliga o banner sem apagá-lo.
- Use as setas para reordenar os banners dentro da mesma posição. Excluir pede confirmação.

---

## 5. Menus, páginas institucionais e textos

### 5.1 Páginas e menus

Caminho: **Loja Virtual → Páginas e menus**

Aba **Páginas institucionais** (ex.: Sobre nós, Trocas e devoluções, Política de privacidade):
- **Título** e **Endereço (slug)**: somente letras minúsculas, números e hífen (ex.: `trocas-e-devolucoes`). A página fica em `/p/endereço` na vitrine.
- **Conteúdo**: texto simples. Separe parágrafos com uma linha em branco. **Não use HTML**: a vitrine mostra o texto como está.
- **Publicada**: desligada, a página não aparece para o comprador.

Aba **Menus** (itens do cabeçalho e do rodapé):
- **Rótulo** (até 60 caracteres) e **Link**. O link pode ser um caminho da loja (`/pagina/trocas`, `/produtos`) ou uma URL completa (`https://...`).
- **Visível**: liga ou desliga o item.
- Use as setas para ordenar os itens.

### 5.2 Textos da loja

Caminho: **Loja Virtual → Marca e textos**
- **Slogan**, **Barra de aviso no topo** (ex.: "Frete grátis acima de R$ 199"), **Sobre a loja**, **WhatsApp**, **Instagram**, **Facebook** e **Texto do rodapé**.

Caminho: **Aparência da loja → aba Textos e região**
- **Link da barra de aviso**, **Texto de parcelamento** (ex.: "em até 6x sem juros") e **Moeda** / **Idioma**.

---

## 6. Promoções e cupons

### 6.1 Cupons

Caminho: **Loja Virtual → Cupons**
- Cadastre cupons com código e desconto, e ative ou inative cada um.
- Cupons são aplicados pelo código no carrinho.

### 6.2 Promoções automáticas (sem código)

Caminho: **Loja Virtual → Promoções**
- Crie faixas de desconto progressivo. Exemplo: "pedido a partir de R$ 200 → 10%" e "pedido a partir de R$ 400 → 15%".
- Você pode limitar a promoção a uma **categoria** da loja e definir uma data **Válida até**.
- O comprador recebe automaticamente o melhor desconto, sem digitar nada.

### 6.3 Frete grátis

Caminho: **Loja Virtual → Frete e entrega → card "Frete grátis"**
- Informe o valor em **Grátis acima de (R$)**. Deixe vazio para não oferecer frete grátis.

> **Cupom de frete grátis:** em **Loja Virtual → Cupons**, crie um cupom do tipo **Frete grátis** (vale para o pedido todo; mínimo e validade continuam valendo). O frete só zera no checkout se o cupom for o maior benefício do pedido.

---

## 7. Frete e retirada na loja

Caminho: **Loja Virtual → Frete e entrega**

### 7.1 Tabela de frete própria (por faixa de CEP)

Na seção **"Tabela de frete própria (por faixa de CEP)"**, cadastre regras. Cada regra tem:
- **Nome** (ex.: "Entrega Grande SP").
- **CEP inicial** e **CEP final** (8 dígitos cada).
- **Valor base (R$)** e **Valor por kg (R$)** (opcional).
- **Prazo (dias)**.
- **Peso máximo (kg)** (opcional; vazio = sem limite).
- **Grátis acima de (R$)** (opcional).
- **Regra ativa**: liga ou desliga a regra.

Quando o comprador digita o CEP, a loja usa a regra que cobre a faixa. A tabela entra no cálculo do carrinho e no checkout.

### 7.2 Retirada na loja

No card **"Retirada na loja"**:
- Ligue **Oferecer retirada na loja**.
- Preencha **Endereço de retirada**, **Pronto em (horas)** e **Instruções** (ex.: "apresentar o número do pedido").

### 7.3 Transportadoras (Melhor Envio)

A cotação por transportadora e o envio das etiquetas **dependem de integração com o Melhor Envio**, **configurada pela equipe de implantação**. Enquanto isso não estiver ativo, use a tabela de faixas de CEP acima.

---

## 8. Formas de pagamento

Caminho: **Loja Virtual → Pagamentos**

- **PIX**: ligado ou desligado. Em **PIX expira em (minutos)** você define o tempo de validade do código. Depois de vencer, o comprador pode gerar um novo. Enquanto o PIX ou boleto estiver válido, o pedido não é cancelado por falta de pagamento.
- **Cartão de crédito**: ligado ou desligado, com **Máximo de parcelas**, **Parcelas sem juros**, **Juros mensal acima disso (%)** e **Parcela mínima (R$)**.
- **Boleto**: ligado ou desligado, com **Vencimento do boleto (dias)**.
- **Antifraude**: **Enviar para análise a partir de (R$)** e **Recusar a partir de (R$)**.

Regras:
- Ao menos uma forma de pagamento precisa ficar ligada.
- O checkout recusa a forma que estiver desligada.

> **Configurado pela equipe de implantação:** a conexão com o **gateway de pagamento** (quem processa de fato o PIX, o cartão e o boleto) e as chaves de acesso. Sem essa conexão, os pagamentos não são cobrados de verdade.
>
> **Cartão via Mercado Pago ainda não está pronto.** A tela de cartão existe, mas a cobrança real depende de integração que ainda não foi feita. Confirme com a equipe de implantação antes de anunciar parcelamento para os clientes.

---

## 9. SEO, domínio próprio e e-mails

Caminho: **Loja Virtual → SEO, domínio e e-mails**

**Aba SEO e rastreio:**
- **Título da loja nos buscadores** (até 70 caracteres).
- **Descrição para buscadores** (até 160 caracteres).
- **Palavras-chave** (ex.: moda, camisetas, presentes).
- **Aparecer nos buscadores (Google)**: deixe **desligado** enquanto a loja estiver em construção.
- **Google Analytics (ID)** e **Meta Pixel (ID)**: cole o código de cada ferramenta (ex.: `G-XXXXXXXXXX`).

**Aba Domínio:**
- **Domínio próprio** (ex.: `www.minhaloja.com.br`). O endereço precisa ser único entre as lojas.
- O sistema confere só o formato e a unicidade. Ele **não verifica** se o DNS já está apontado.

> **Configurado pela equipe de implantação:** o apontamento do domínio no DNS (registro do seu domínio), o certificado HTTPS e a publicação do endereço.

**Aba E-mails:**
- **Nome do remetente**, **Responder para**, **Receber aviso de novo pedido em** e **Assinatura dos e-mails**.
- Ligue ou desligue: aviso de novo pedido ao lojista, confirmação de pedido ao cliente, aviso de envio com rastreio e lembrete de carrinho abandonado.

> **Configurado pela equipe de implantação:** o servidor de e-mail (SMTP). Sem ele, os e-mails não são enviados.

---

## 10. Equipe e papéis

Caminho: **Loja Virtual → Usuários e permissões**

Cada pessoa da equipe tem **Nome**, **E-mail**, **Papel** e **Acesso ativo** (desligado, a pessoa perde o acesso sem ser apagada). Para remover, use o botão de exclusão e confirme.

Papéis disponíveis:

| Papel | O que pode fazer |
|---|---|
| **ADMINISTRADOR** | Tudo. É o único que altera a equipe, a aparência (tema e marca), a configuração de pagamento, a configuração geral e a integração com o ERP. |
| **GERENTE** | Quase tudo, exceto o que é só do administrador. Pode consultar a equipe. |
| **PEDIDOS** | Pedidos, devoluções, clientes, carrinhos abandonados e relatórios. Pode ver o estoque. |
| **CATALOGO** | Produtos, categorias, variantes e estoque. |
| **MARKETING** | Avaliações, banners, cupons, páginas e menus. |

Como funciona o acesso:
- Hoje a pessoa **não recebe convite por e-mail**. O login (usuário e senha) é criado à parte, pela equipe de implantação, com o **mesmo e-mail** cadastrado aqui. Quem não tiver login não entra no painel, mesmo estando na lista.
- O papel vale a partir do cadastro: se a pessoa não estiver na lista, ela segue com o acesso geral que o login já tem.

> **Configurado pela equipe de implantação:** a criação do login de cada pessoa.

---

## 11. Pedidos em quadro

Caminho: **Loja Virtual → Pedidos**

- A tela mostra os pedidos em **Quadro** (cartões por etapa). O seletor **Quadro / Lista** troca a visualização.
- Cada cartão mostra o número do pedido, o cliente, a data e o total.
- O botão de cada cartão leva o pedido para a **próxima ação** (ex.: confirmar, preparar, enviar). Esse botão é o único que muda a etapa.
- **Cancelar pedido** pede confirmação antes de cancelar.
- **Histórico completo** mostra a lista de todos os pedidos.
- Clique no pedido para ver os itens, o pagamento, o endereço e o rastreio.

Para a vitrine e a conferência: a etapa do pedido é a mesma que o cliente vê em **Meus pedidos**.

---

## 12. Devoluções e avaliações

### 12.1 Devoluções

Caminho: **Loja Virtual → Devoluções**
- Cada solicitação mostra pedido, cliente, data, motivo, valor do pedido e situação.
- Ações: **aprovar** ou **recusar** a solicitação, e **concluir** a devolução depois de recebida.
- **Troca** (marcada como "Troca"): o comprador pede outra opção do mesmo produto (tamanho, cor) com o mesmo preço. Ao aprovar, a opção nova fica reservada; ao receber a original, conclua informando o rastreio do novo envio. Dá para **cancelar a troca** aprovada (libera a reserva) ou concluir em dinheiro ou vale-troca. Para outro produto ou preço diferente, use o vale-troca. A nota fiscal da troca não é emitida por aqui.
- Reembolso: ao concluir a devolução o sistema pede o estorno ao gateway (na prática depende da conexão da seção 8).
- Reembolso avulso: no detalhe do pedido, em **Pagamentos**, use **Reembolsar** (total ou parte). Isso não cancela o pedido nem devolve estoque. Ali também se aprova ou recusa o pagamento retido pelo antifraude.

### 12.2 Avaliações

Caminho: **Loja Virtual → Avaliações**
- Veja a nota, o comentário, o produto e o cliente.
- Use **Na vitrine** para mostrar ou esconder a avaliação no site.
- **Responder avaliação** abre uma resposta do lojista, visível junto ao comentário.
- Em **Configurações da loja → Avaliações** dá para exigir aprovação antes de publicar; elas aparecem na coluna **Aguardando aprovação**.

---

## 13. Clientes, carrinhos e estoque

- **Loja Virtual → Clientes da loja**: lista de compradores cadastrados.
- **Loja Virtual → Carrinhos abandonados**: carrinhos que o cliente não finalizou. Com o e-mail de lembrete ligado (seção 9), o cliente recebe um aviso.
- **Loja Virtual → Estoque da loja**: ajuste rápido de quantidade por produto ou SKU.

---

## 14. Produtos, categorias e atributos

- **Loja Virtual → Produtos**: cadastro de produtos, variantes (tamanho, cor etc.) e fotos. Há ação em lote para ativar ou inativar produtos, reajustar preço em porcentagem e mudar de categoria.
- **Loja Virtual → Categorias**: organize o catálogo. A categoria aparece na home e nos filtros da vitrine.
- **Loja Virtual → Atributos de Categoria**: campos extras (ex.: tamanho, voltagem) usados nos filtros.

---

## 15. Relatórios e desempenho

- **Loja Virtual → Visão geral**: resumo do período, com faturamento por dia, o que precisa de atenção agora e os mais vendidos.
- **Loja Virtual → Desempenho**: gráfico de vendas por dia e lista de mais vendidos.
- **Exportar para planilha**: ainda não está disponível na tela. Por enquanto, use as telas acima para conferir os números.

---

## 16. O que a equipe de implantação configura

Esses itens não são feitos pelo painel da loja. Peça para a equipe de implantação antes de ir ao ar:

| Item | Onde você vê o efeito |
|---|---|
| Gateway de pagamento (PIX, cartão, boleto) e chaves de acesso | Seção 8 |
| Melhor Envio (cotação de transportadora e etiquetas) | Seção 7.3 |
| Servidor de e-mail (SMTP) | Seção 9, aba E-mails |
| Domínio próprio: apontamento no DNS e HTTPS | Seção 9, aba Domínio |
| Login dos usuários da equipe | Seção 10 |
| Integração de cartão com Mercado Pago | Seção 8 |

---

## 17. Checklist antes de divulgar a loja

1. Logo (claro e escuro), favicon e imagem de compartilhamento enviados.
2. Cores, fonte e botões revisados na prévia, nos modos claro e escuro.
3. Seções da home ordenadas; pelo menos um banner ativo.
4. Páginas institucionais publicadas (trocas, privacidade) e menus com os links corretos.
5. Frete configurado (tabela por CEP e/ou grátis acima de um valor; retirada se oferecer).
6. Pelo menos uma forma de pagamento ligada e **testada** pela equipe de implantação.
7. SEO preenchido. **Aparecer nos buscadores** só ligado quando a loja estiver pronta.
8. Domínio e e-mails funcionando (confirmado pela equipe de implantação).
9. Equipe cadastrada, com o papel certo para cada pessoa.
