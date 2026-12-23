# Notas de versão — entregas de 19 a 23 de dezembro de 2026

Resumo, para clientes e equipe comercial, do que foi entregue nos produtos do Cactus ERP entre 19 e 23 de dezembro de 2026. Os itens estão agrupados por produto.

## Loja Virtual

A Loja Virtual passou a ser totalmente personalizável por loja, no modelo *white label*: cada lojista vê a própria marca, e não a do Cactus.

- **Tema por loja:** cores, fontes, formato dos botões e cards, densidade da página e número de colunas da vitrine são configuráveis, com prévia antes de publicar. A cada loja cabem o próprio logo (claro e escuro), o favicon e as imagens de marca.
- **Vitrine com endereço próprio:** a loja pode ser acessada pelo domínio do próprio lojista.
- **Home e páginas:** a página inicial é montada por seções, na ordem definida no tema. Há banners, menus e páginas de conteúdo, além de páginas de produto com endereço amigável para busca.
- **Vitrine mais completa:** filtros, ordenações, busca com sugestões, produtos relacionados, avaliações dos clientes e cotação de frete direto na página do produto.
- **Painel e administração do lojista:** visão geral, pedidos em quadro (kanban), edição em lote de produtos, fotos por arrastar e soltar, promoções, clientes, carrinhos abandonados, controle de estoque da loja, SEO, e-mails e relatórios com exportação em PDF e planilha.
- **Equipe e papéis:** o lojista convida pessoas para a equipe da loja, com papéis definidos sobre o que cada um pode fazer no painel.
- **Frete:** cálculo por peso e dimensões de cada produto, inclusive por variante, com volumes e peso cubado. Há também frete por tabela de CEP e opção de retirada na loja.
- **Cupom de frete grátis:** a loja pode oferecer um cupom de frete grátis. O cliente vê o aviso no carrinho e no checkout, com o valor original do frete riscado.
- **Pagamento por PIX:** o cliente vê a contagem regressiva até o vencimento do PIX, recebe aviso quando ele está para expirar e pode gerar um novo PIX se o anterior vencer. Pagamentos com PIX atualizam a situação do pedido na hora da confirmação.
- **Parcelas com juros:** o parcelamento com juros entra no valor total do pedido, e a quantidade de parcelas sem juros é configurada por loja.
- **Devoluções e avaliações em kanban:** o lojista acompanha as devoluções e as avaliações de clientes em quadros, arrastando cada item de etapa.
- **Documentação:** foi publicado um guia do lojista, cobrindo aparência, home, frete, pagamentos, equipe, pedidos e relatórios.
- **Segurança e desempenho da loja:** políticas de acesso mais rígidas no painel, cabeçalhos de segurança, proteção no download de imagens externas e páginas mais rápidas para carregar.

## PDV (frente de caixa)

- **Divisão de conta e operação de bares e restaurantes:** divisão da conta por itens, em partes iguais ou por valor livre. Há também taxa de serviço, pré-conta, transferência de mesa e junção de contas.
- **Autorização do gerente por cartão:** ações que exigem gerente podem ser autorizadas com um cartão de identificação, além da senha.
- **Inicialização mais rápida:** a tela de login do PDV passou a abrir em cerca de 17 segundos, antes de 27 a 30 segundos.
- **Fechamento cego:** no fechamento de caixa, o operador informa os valores contados sem ver antes o total esperado, o que reduz erros e fraudes. Vale também para o Relatório Z.
- **Reimpressão auditada:** a segunda via de cupom fica registrada.
- **Correções e ajustes de tela:** tela principal com grade mais clara e leitura a distância, alertas sem texto cortado, tabelas sem rolagem horizontal, menu compacto, sangria e suprimento ajustados, cancelamento de item com quantidade formatada corretamente e tela de quiosque mais legível.
- **Sincronização de produtos:** produtos cadastrados no ERP chegam ao PDV, e a tela de faixas de preço aceita percentual de desconto.
- **Consulta e pesquisa mais rápidas:** a busca de produtos ficou mais ágil, com resultados limitados e indexados.
- **Segurança do caixa:** ao sair do sistema, a venda em andamento do operador anterior é limpa.
- **Nota fiscal de consumidor (NFC-e):** a NFC-e do PDV passou a considerar os tributos de IBS e CBS (reforma tributária) a partir das informações do produto.

## ERP (retaguarda)

Foram incluídos agentes de inteligência artificial que sugerem ações, mas nunca executam nada sozinhos: quem aprova é a pessoa responsável.

- **Conciliação bancária assistida:** o sistema sugere ligações entre lançamentos do extrato e os lançamentos do financeiro, com uma pontuação de confiança. O usuário aceita ou rejeita cada sugestão.
- **Preço e margem:** sugestões de reajuste de preço pela margem ou pelo custo, e de promoção para produtos com estoque parado. Cada sugestão mostra o impacto antes de ser aceita, e pode ser rejeitada com motivo.
- **Qualidade do cadastro:** um agente verifica NCM, código de barras (GTIN), descrição, unidade, categoria e marca, além de apontar possíveis produtos duplicados. Ele não apaga nada, apenas sinaliza.
- **Chave própria de IA por empresa:** cada empresa pode usar a própria chave de IA em nuvem, guardada de forma cifrada. O recurso vem desligado por padrão.
- **Cobrança:** o agente de cobrança prioriza clientes inadimplentes e redige a mensagem, com o nome do cliente.
- **Reposição de estoque:** aviso semanal de produtos que precisam ser repostos.

## Fiscal

- **Reforma tributária (IBS e CBS):** a NFC-e da loja, no regime normal, passou a trazer os códigos de situação tributária (CST) de ICMS, PIS e COFINS, além do IBS e da CBS do cadastro de cada produto. A NF-e também passou a aceitar os casos de diferimento e de tributação regular de IBS e CBS. Essas funções ficam atrás de uma chave de ativação, até que o layout seja confirmado com a SEFAZ.
- **Certificado digital A3:** suporte a certificados A3 instalados no Windows ou em token. Enquanto o ambiente estiver em homologação, a emissão fica travada para envio somente à homologação, e a trava vale também para NFC-e, CT-e, MDF-e e NFS-e.

## Limitações conhecidas e próximos passos

- **Cartão de crédito pelo Mercado Pago:** ainda pendente. PIX e boleto estão disponíveis.
- **Emissão real na SEFAZ:** ainda não foi testada em ambiente real. Os testes feitos até aqui foram em homologação.
- **Reforma tributária:** a CBS de 2027 e as notas técnicas do Simples Nacional dependem de publicação de normas. Os campos de IBS e CBS ficam ativados somente quando o layout for confirmado.
- **PDV:** para sincronizar com o ERP, é preciso gerar o client de sincronização antes do primeiro uso.
