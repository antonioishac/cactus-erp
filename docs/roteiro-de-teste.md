# Roteiro de teste manual

Atalhos, menus e variáveis foram conferidos no código; os cenários em si não foram executados ao escrever este roteiro.
Caminhos relativos à raiz `cactus-erp`. Anote o que divergir do "Esperado".

## 1. Subir o ambiente

Pré-requisitos: MySQL local (`cactus-mysql`), RabbitMQ, Java, Maven, Node.

1. Se as senhas dos bancos não forem as padrão, defina `CACTUS_<SERVICO>_DB_PASSWORD`; RabbitMQ usa
   `CACTUS_RABBITMQ_USER` / `CACTUS_RABBITMQ_PASSWORD`.
2. Compile (com os serviços parados): `cd cactus-erp-sistema; mvn clean package -DskipTests`
3. Serviços: `python tools/massa-demo/stack.py subir` (parar: `derrubar`). Esperado: cada serviço responde `ok`.
   Logs em `tools/massa-demo/logs`.
4. O `stack.py` **não** sobe o `mobile-bff-service` (8095, usado nos alertas do celular):
   `java -jar cactus-erp-sistema/mobile-bff-service/target/mobile-bff-service-0.1.0-SNAPSHOT.jar`
5. Web do ERP: `cd cactus-erp-web; npm install; npm run dev` → http://localhost:5173
6. Loja: `cd cactus-loja-web; npm install; npm run dev` → http://localhost:3000 (a loja vem de
   `LOJA_SUBDOMINIO` no `.env.local`; outra loja: `http://<subdominio>.localhost:3000`).
7. PDV: faça **antes** o backup da seção 2.

Dados de demonstração: ver `tools/massa-demo/README.md`. Os scripts de compras não são idempotentes.

## 2. Backup do banco do PDV (obrigatório)

O PDV aplica sozinho as migrations pendentes (Flyway) ao abrir, no banco real `cactus_pdv`.
A **V24** tira login, senha e crachá dos operadores com login repetido: fica o vinculado ao ERP
(ou o de maior ID). Histórico de caixa é preservado.

Veja antes quem será afetado e em que versão o banco está:

```sql
SELECT LOGIN, COUNT(*) AS QTD, GROUP_CONCAT(ID) AS IDS
FROM cactus_pdv.PDV_OPERADOR WHERE LOGIN IS NOT NULL GROUP BY LOGIN HAVING COUNT(*) > 1;
SELECT version, success FROM cactus_pdv.flyway_schema_history ORDER BY installed_rank;
```

Backup (pede a senha do MySQL; guarde o arquivo fora do repositório, pois contém dados pessoais):

```powershell
docker exec -it cactus-mysql sh -c "mysqldump -uroot -p --single-transaction --routines --triggers --result-file=/tmp/cactus_pdv.sql cactus_pdv"
docker cp cactus-mysql:/tmp/cactus_pdv.sql C:\backup\cactus_pdv.sql
```

Para restaurar: recrie o banco `cactus_pdv` vazio e rode
`docker exec -it cactus-mysql sh -c "mysql -uroot -p cactus_pdv < /tmp/cactus_pdv.sql"`.

## 3. PDV

Compile e abra: `cd cactus-pdv; .\mvnw.cmd clean package -DskipTests`, defina `DB_PASSWORD` e rode
`.\executar-pdv.cmd` (sem ERP) ou `.\executar-pdv-sync.cmd` (com ERP).
Variáveis abaixo: defina no mesmo terminal **antes** de abrir.

| Tecla | Ação | Tecla | Ação |
|---|---|---|---|
| F1 / F2 | Cancelar item / venda | F8 / F9 | Suprimento / sangria |
| F3 | Quantidade | F11 | Buscar produto |
| F4 / F6 | Acréscimo / desconto | F12 | Menu principal |
| F5 | Cliente | Ctrl+M / Ctrl+B | Mesas / comandas |
| F7 | Finalizar | Ctrl+F12 | Importar conta |
| Ctrl+E | Venda em espera | Ctrl+T | TEF |
| Ctrl+O | Orçamento do ERP | Ctrl+D / Ctrl+Shift+D | Vendedor da venda / do item |

Menu (F12): 1 Fechar, 2 Fech. temporário, 3 Trocar operador, 4 Conferência, 5 Abrir movimento, 6 Reimprimir,
8 Consultar cupom, 9 Consulta produto, B Bloquear, S Sincronização, P Pedidos da loja, K Cartão de autorização,
C Configurações, 0 Sair.

| Cenário | Passos | Esperado |
|---|---|---|
| Venda simples | Login; F12 → 5 abre movimento; bipe 2 itens; F3; F7; pague em dinheiro a mais | Total correto, troco, cupom finalizado |
| Alçada | Item com F1 ou desconto alto com F6 | Pede gerente/supervisor (F2 usuário+senha, F3 cartão) |
| Venda em espera | Com itens, Ctrl+E; venda outra; Ctrl+E de novo | Primeira venda volta com os itens |
| Orçamento | Aprove um orçamento no ERP; sync ligado; Ctrl+O e importe (F8) | Itens entram no cupom; orçamento fica reservado |
| Vendedor | Ctrl+D; selecione um item; Ctrl+Shift+D e escolha outro | Venda com um vendedor, item com o outro |
| Fechamento cego | F12 → 1 e conte o caixa | Esperado/diferença ocultos até gravar a contagem |

**Salão (mesa/comanda).** Ctrl+M, abra uma mesa, lance itens (ENTER), F2 "Conta": 1 pré-conta, 2 taxa de serviço,
3 dividir, 4 transferir, 5 juntar, 6 cozinha/bar, 7 couvert.

| Cenário | Passos | Esperado |
|---|---|---|
| Taxa | F2 → 2 liga e desliga | Total muda pelo percentual da loja; bloqueado após dividir |
| Dividir | F2 → 3, partes iguais em 2 | Soma das partes = total; fecha no cupom único (F8 importa) |
| Couvert | `CACTUS_PDV_COUVERT_PRODUTO=<código de barras ou balança>`; F2 → 7; 3 pessoas | 3 unidades; taxa só incide se `CACTUS_PDV_COUVERT_TAXA=true` |

**Adicionais, combos e leve X pague Y** (exigem sincronização e produto ligado ao cadastro do ERP):
cadastre adicionais no produto da loja ("Complementos / opções") e a oferta em Loja Virtual → Promoções
("Preço por horário e combos"); sincronize (F12 → S, F5); venda o produto no PDV.
Esperado: diálogo "Adicionais" soma o preço; o desconto da oferta aparece quando as quantidades são atingidas.

**Quiosque.** `CACTUS_PDV_QUIOSQUE=true`, `CACTUS_PDV_TEF_MODO=simulado` (só teste); faça login com movimento aberto.
Esperado: tela de autoatendimento; venda paga sem operador; parado por 120 s avisa e cancela 30 s depois;
sair e item restrito (`CACTUS_PDV_QUIOSQUE_SUBGRUPOS_RESTRITOS`) pedem gerente/supervisor.

**Sincronização com o ERP.**
1. No web, Sincronização PDV → Clientes de Loja (OAuth2): gere o client (o segredo aparece uma única vez).
2. Copie `cactus-pdv/sync.env.exemplo` para `sync.env`, preencha e abra com `executar-pdv-sync.cmd`.
3. F12 → S, F9 testar conexão. Esperado: resposta OK e indicador verde.
4. Altere o preço de um produto no ERP, F5. Esperado: preço novo no PDV.
5. Para enviar vendas, defina `CACTUS_SYNC_ENVIO_A_PARTIR_DE` (data) e `CACTUS_SYNC_DEPOSITO_ID`.
   Esperado: venda em Vendas → Vendas do PDV e baixa de estoque; F6/F7 reenviam rejeitados.

## 4. Loja virtual e delivery

Administração no web, em Loja Virtual.

| Cenário | Passos | Esperado |
|---|---|---|
| Compra | Na loja, adicione produto com adicionais, informe CEP, finalize com PIX | Pedido criado; botão "já paguei" só com `LOJA_PAGAMENTO_DEMO=1` |
| Quadro | Loja Virtual → Pedidos, visão Quadro | Pedido aparece e avança de status |
| Balcão | PDV F12 → P | Pedido da loja listado; F5 atualiza |
| Entregador | Loja Virtual → Entregadores → Gerar link; atribua o pedido; abra o link | Vê a entrega sem login; link antigo deixa de valer |
| Acerto | Entregadores → Acerto (pedido pago em dinheiro) | Título baixado no caixa/conta escolhido |
| Promoções | Crie combo e cupom; monte o carrinho | Desconto aplicado |

App Flutter (opcional, só PIX): `cd cactus-app-delivery; flutter run --dart-define=API_URL=http://10.0.2.2:8092 --dart-define=LOJA_SUBDOMINIO=<loja>`

## 5. Web do ERP

Entre em http://localhost:5173 (usuário `admin`; a senha inicial é a de `CACTUS_ADMIN_SENHA_INICIAL` ou a padrão de
desenvolvimento, com troca no primeiro acesso).

| Área (menu) | Passos | Esperado |
|---|---|---|
| Ordem de Serviço | Ordens de Serviço: abra, inclua equipamento e itens, mude o status, encerre e reabra | Evolução registrada em cada passo |
| Orçamento e alçada | Vendedores: defina o limite e o usuário. Com esse usuário, Orçamentos: desconto acima do limite | Alerta de alçada; Enviar/Aprovar bloqueados sem `VENDAS_APROVAR_DESCONTO` |
| Orçamento | Dentro do limite: Enviar → Aprovar | Situação APROVADO; disponível no PDV (Ctrl+O) |
| Compras | Sugestão de compra → Requisições → cotação (link do fornecedor em janela anônima) → Pedidos → receber | Pedido gerado; estoque e contas a pagar atualizados |
| NF-e de entrada | Compras → Entrada por NF-e: importe um XML | Itens conciliados ou pedindo de-para |
| BI | Execução do ETL: executar; abrir Faturamento, Mais vendidos, Valor de Estoque | Números batem com as vendas e saldos do teste |
| Relatórios | Estoque → Central de relatórios; Compras, Vendas e OS → Relatórios; aplicar filtros e exportar | Arquivo abre e totais batem com a tela |

Fiscal: não transmita em produção. Testes com certificado só em homologação
(`docs/claude/homologacao-certificado-a3.md`).

## 6. Celular (`/m`)

Menu do usuário → "Painel no celular", ou http://localhost:5173/m.
Abas (conforme permissão): Início, Repor, Tarefas, Entrada, Contagem, Separação, Consulta, Vendidos, Financeiro, Alertas.

- Sem aparelho: modo de dispositivo do navegador (F12 → ícone de celular).
- Android real por USB: `adb reverse` das portas 5173 e 8081–8097 mantém o endereço `localhost` (login e câmera
  funcionam). Acessar pelo IP da máquina não é suficiente para login/câmera.

| Cenário | Passos | Esperado |
|---|---|---|
| Consulta | Aba Consulta: leia ou digite um código | Produto e saldo |
| Contagem | Abra um inventário no web; conte na aba Contagem, desligue a rede e conte mais | Contagens enviadas quando a rede volta |
| Entrada | Aba Entrada: leia a chave da NF-e | Nota localizada para recebimento |
| Alertas | Com o `mobile-bff-service` no ar | Alertas e histórico carregam |

## 7. Ao terminar

`python tools/massa-demo/stack.py derrubar`; encerre o `mobile-bff`, o web e a loja (Ctrl+C); remova as variáveis
de teste (quiosque, TEF simulado, couvert). Pendências encontradas vão para o `BACKLOG.md`.
