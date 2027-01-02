# Backlog — Cactus ERP

Índice acionável do que falta. **Este painel (topo) é o que se mantém atualizado**:
ao terminar um item, tire-o daqui (o rastro detalhado fica no histórico abaixo);
ao achar um item novo, entre aqui primeiro e só depois detalhe embaixo.
Última reorganização: 2026-12-15. Nada aqui impede o uso normal do sistema,
exceto a obrigação legal marcada com 🔴.

## Parecer contábil-fiscal (2027-01-02) — `docs/claude/parecer-contabil-fiscal.md`

- [x] Documento da venda online configurável (`/api/v1/documentos-venda-online`; interestadual sempre NF-e), alíquotas IBS/CBS 2027 e plano de contas + regras padrão. Reiniciar fiscal, cadastro-base e contabilidade.
- [ ] (ALTA) PIS/Cofins em 2027: o motor da NF-e ainda calcula e deduz da base de IBS/CBS se o grupo tiver CST tributado.
- [ ] Evento contábil de recebimento em dinheiro no PDV (hoje o saldo fica em Clientes).
- [ ] Devolução a partir de NFC-e; tela web do documento da venda online; forçar NF-e se a loja vender a contribuinte (Ajuste SINIEF 23/26).

## Comercial / Financeiro: fluxo orçamento → caixa percorrido ao vivo (2026-12-31)

Corrigido: valores com fração de centavo em orçamento, venda e OS (título de 13,991 ficava "parcial" depois de pago 13,99; `financeiro` V16 acerta os abertos); usuário do token gravado em baixa, movimento e transferência; OFX com vírgula decimal dava erro 500 (e acentos em UTF-8 quebravam); conciliação manual aceitava lançamento de outra conta; painel com faturamento de hoje e "mais vendidos/vendedores/formas" vazios até a carga noturna; frete ausente no detalhe da venda/orçamento (a conta não fechava); proposta em PDF sem condição de pagamento e com o endereço cortado; depósito e conta bancária exibidos como `#id`. Reiniciar vendas, financeiro, os e business-intelligence.

Falta, por prioridade:
1. [x] CPF/CNPJ validado na API (cliente, fornecedor, colaborador, transportadora e empresa), incluindo CNPJ alfanumérico; só documento novo ou alterado é conferido, o legado continua editável (2027-01-02). Falta: NF-e/SPED e outros pontos que fazem `replaceAll("\\D")` no CNPJ ainda não aceitam o alfanumérico.
2. ~~Atalho venda→títulos, recibo, envio por e-mail/WhatsApp~~ — feito (2027-01-02). E-mail leva o texto (o SMTP do `common` não anexa o PDF); SMTP em `CACTUS_VENDAS_EMAIL_*` e `CACTUS_FINANCEIRO_EMAIL_*`, testado só com servidor local.
3. [x] Status de OS ganhou "final" (os V6): encerrar move para o primeiro status final, reabrir volta ao anterior e OS encerrada não volta a status não final (2027-01-02).
4. [x] Erro 400 de corpo inválido diz o campo (ex.: `enderecos[0].principal`), em todos os serviços após rebuild (2027-01-02).
5. [x] A recusa de saldo cita o produto montado, o insumo, o saldo e o necessário (2027-01-02).
6. ~~Estorno, cancelamento, renegociação, cheques, cartão e EDI~~ — percorrido (2027-01-02). Corrigido: retorno CNAB240 baixava título de outra conta (nosso número repetido); reimportar o retorno duplicava baixa parcial; valor inválido no retorno dava 500; remessa em caixa interno/título de outra empresa; venda confirmada não tinha botão Cancelar. Falta (menor): cheque em conta inexistente responde 409 genérico (só por API); venda com título renegociado não pode ser cancelada (acerto manual).

## CRM / OS / Vendas: lacunas frente a ERPs de mercado (2026-12-28, priorizado)

- [x] COM-01 Proposta comercial em PDF do orçamento de venda + orçamento isolado por empresa (vendas V11; os antigos sem venda seguem visíveis a todas).
- [x] COM-02 OS: contratos de manutenção preventiva (`/os/contratos`), abertura diária da OS (os V3); períodos atrasados viram uma OS só.
- [x] COM-03 CRM por empresa (entregue como CCG-13, crm V3, commit daf40ca6); registros antigos sem empresa só para `CRM_GERENCIAR`.
- [x] COM-04 OS: encerrar baixa as peças (`ORDEM_SERVICO`, depósito escolhido) e gera título a receber (parcelas mensais; `faturar` desligável), com saga; reabrir cancela o título (409 se houver baixa) e devolve o estoque (os V4). Fora: NFS-e automática no encerramento (segue o botão "Gerar NFS-e"), lançamento contábil da OS e baixa retroativa das OS já encerradas. Resposta perdida do estoque na baixa não é compensada (mesma limitação de vendas).
- [x] COM-05 Vendas: alçada de desconto por vendedor (`VENDAS_APROVAR_DESCONTO`, vendas V13/seguranca V25; vazio = sem limite) e orçamento ENVIADO/APROVADO vencendo de hora em hora. Regra da alçada (vendas V14, `vendedor.usuario_id`): vale a do usuário logado. Com vendedor vinculado ao usuário, a alçada dele (vazia = sem limite), seja qual for o vendedor do documento; sem vínculo e com `VENDAS_APROVAR_DESCONTO`, a do vendedor do documento (acima disso fica registrado como aprovado); sem vínculo e sem a permissão, a menor entre a do vendedor escolhido e `CACTUS_VENDAS_DESCONTO_PADRAO` (10%). Vincular os usuários no cadastro de vendedor (quem tem `VENDAS_GERENCIAR` pode alterar o vínculo). Limite conhecido: preço unitário abaixo da tabela não conta como desconto.
- [x] COM-06 CRM: orçamento gerado da oportunidade (rascunho no vendas-service com o token do usuário; crm guarda `orcamento_id`, V4), previsão ponderada por mês e perdas por categoria (`/crm/previsao`). Itens são incluídos na tela do orçamento.

## Compras / Cadastro / GED: lacunas frente a ERPs de mercado (2026-12-28, priorizado)

- [x] CCG-1 GED: busca por texto/pasta/tipo e vencimento de documentos (a lista sem filtro ocultava os anexados).
- [x] CCG-2 Cadastro: reajuste de preços de venda em massa, com prévia (web: Produtos > Reajustar preços; filtro por nome).
- [x] CCG-3 Compras: mapa comparativo de preços na cotação.
- [x] CCG-4 GED por empresa: documento e pasta novos ficam na empresa ativa; tipo de documento é catálogo compartilhado. **Decisão** para o legado: só o vínculo `EMPRESA` identifica a empresa na migração (os demais, produto/fornecedor, são cadastros compartilhados); o restante fica sem empresa e aparece apenas para quem tem `GED_GERENCIAR`. Pastas antigas seguem compartilhadas.
- [x] CCG-5 GED: aviso de vencimento no sino (30 dias) e edição de metadados (`PUT /documentos/{id}`).
- [x] CCG-6 Compras: avaliação de fornecedor (Pedidos > Avaliar fornecedores).
- [x] CCG-7 Cadastro: histórico de preço de venda (aba Preços do produto) e reajuste por subgrupo/marca.
- [x] CCG-8 Compras: encerrar saldo de pedido parcialmente recebido (antes ficava pendente para sempre e sem conta a pagar do que chegou).
- [x] CCG-9 Compras: segundo limite de valor que exige dois aprovadores diferentes (Compras > Configuração).
- [x] CCG-10 Compras: devolução a fornecedor sem NF-e (saída de estoque + abatimento no contas a pagar; o que exceder o saldo vira crédito exibido na devolução). Só após o contas a pagar existir (pedido recebido/saldo encerrado ou entrada por NF-e). Falta: documento fiscal (contador), lançamento contábil e estorno da devolução.
- [x] CCG-11 Compras: cotação respondida pelo fornecedor por link (Cotação > Link do fornecedor; token gravado só como hash, validade 7 dias, revogável). Envio por e-mail depende de SMTP.
- [x] CCG-12 Compras: mostrar no pedido as contas a pagar geradas (inclui as de NF-e importada; precisa de `FINANCEIRO_CONSULTAR`).
- [x] CCG-13 CRM por empresa (lead, oportunidade, atividade, interação): registro novo fica na empresa ativa e os filhos herdam a do pai. **Decisão** para o legado: o schema do CRM não tem de onde derivar a empresa (vendedor e usuário são de outros serviços), então fica sem empresa e só aparece para quem tem `CRM_GERENCIAR`. Estágios do funil seguem compartilhados.

## Suprimentos: ciclo completo percorrido ao vivo (2026-12-31)

- [x] SUP-01 Custo de entrada pelo valor líquido (desconto) com rateio de frete/seguro/despesas; antes o estoque entrava pelo preço cheio. Saldos já lançados não são recalculados.
- [x] SUP-02 Cotação sem fornecedor/produto duplicado (dobrava a quantidade do pedido); pedido gerado herda data, previsão de entrega e parcelas ("30/60/90"); parcelas em centavos.
- [x] SUP-03 Recusa do estoque/financeiro chega como mensagem (422), sem JSON/URL; recebimento na tela já preenchido e cria o lote na hora.
- [x] SUP-04 Recusa segundo inventário em aberto com os mesmos produtos. Reiniciar gestao-compras e controle-estoque.

Faltam para competir (por prioridade):

- [x] SUP-05 Inventário compara com o saldo no momento da contagem (`contadoEm` enviado pelo coletor sem rede); movimentos antes/depois não viram ajuste. Inventários já contados antes desta versão mantêm o saldo da abertura.
- [x] SUP-06 Inventário por lote (linha por lote + resto sem lote; "Incluir lote" na contagem) e transferência com escolha de lote e saldo por lote; lote escolhido não fica negativo.
- [x] SUP-07 Recebimento manual atualiza último preço de compra e custo do produto. Validado ao vivo (controle-estoque e gestao-compras reiniciados).
- [x] SUP-08 Requisição, pedido e cotação recusam fornecedor/colaborador inexistente ou inativo (422). O colaborador só passa a ser conferido depois de **reiniciar o seguranca-service** (permissão nova do token de serviço); até lá o gestao-compras deixa passar e registra aviso.
- [x] SUP-09 Transferência com vários itens por documento (grava e avança tudo ou nada), saldo disponível da origem no formulário e mensagem de saldo com o nome do produto. Validado ao vivo.
- [x] SUP-10 PDF do pedido, envio por e-mail ao fornecedor (`CACTUS_COMPRAS_EMAIL_*`), data/previsão e atraso na lista, filtro "Somente atrasados". Validado com SMTP local. Pendente: credenciais SMTP reais; o e-mail leva os itens no texto, sem o PDF anexo (o `SmtpCliente` do common não anexa).
- [x] SUP-11 Cotação aberta: excluir item ou fornecedor lançado errado. Validado ao vivo.
- [x] SUP-12 Devolução de compra gera evento contábil `COMPRA_DEVOLVIDA` e pode ser estornada (estoque volta, abatimento desfeito). Pendente: reiniciar **seguranca-service** (sem isso o estorno é recusado pelo financeiro, sem mexer no estoque) e **contabilidade-service** (aceitar o evento; os pendentes ficam na fila), e cadastrar a regra contábil do evento.

## Financeiro / Contábil / BI: lacunas frente a ERPs de mercado (2026-12-28, priorizado)

- [x] FIN-G1 DRE gerencial (receitas × despesas das contas, contra o período anterior) — `/contabilidade/dre`.
- [x] FIN-G2 Projeção de caixa partindo do saldo atual das contas, com vencidos e alerta de saldo negativo (em Fluxo de Caixa). Recebíveis de cartão ainda não entram.
- [x] FIN-G3 Régua de cobrança interna: fila de vencidos por etapa (1/8/16/31 dias, fixas) e histórico de contatos/promessas — `/financeiro/cobranca`. Promessa com data passada é recusada. Envio automático de mensagem depende de provedor externo.
- [x] FIN-G4 Orçamento (orçado × realizado) mensal por conta/centro de custo (`/contabilidade/orcamento`).
- [x] FIN-G5 DRE por centro de custo e exportação PDF/Excel (`/contabilidade/dre`).
- [x] FIN-G6 Lançamentos recorrentes em contas a pagar/receber (`/financeiro/recorrentes`), geração mensal a pedido e sem duplicar. Geração automática do mês corrente todo dia às 04:15, por empresa (`cactus.financeiro.recorrentes.cron`; `-` desliga).

## BI: painel do dono (2026-12-28, priorizado)

Já existia: comparativo com o período anterior, ranking de vendedor/produto/forma de pagamento, canais B2B/PDV, /m com vendas de hoje e ontem.

- [x] BI-01 Meta mensal por filial com realizado, projeção, quanto falta por dia e mês contra o mês anterior (Faturamento e /m); "vendido hoje" recarrega a cada 15 min (antes só na carga das 02h).
- [x] BI-02 Loja online/app no faturamento (canal LOJA; BI lê `cactus_loja`). Ranking por produto/pagamento também inclui a loja (BI-05).
- [x] BI-03 Filiais lado a lado na tela de Faturamento: permissão BI_COMPARAR_FILIAIS (ADMIN/GERENTE), valendo por filial; a lista vem do seguranca-service, nunca do pedido.
- [x] BI-04 Margem bruta por dia/vendedor/produto (só com CUSTO_CONSULTAR), com o custo gravado no movimento de baixa no dia da venda. Kit/montagem e item sem baixa ficam fora da margem ("com custo" mostra a cobertura).
- [x] BI-05 Ranking de vendedor inclui o operador do PDV (login novo no envio; antigos saem como "Operador de caixa #id"); loja entra no ranking por produto/pagamento, mais vendidos e vendas por hora.

## Painel

### Lacunas do PDV frente ao mercado (2026-12-28)
- [x] Bar/restaurante: comanda de produção (mesa/comanda, menu F2 > 6), só itens novos e aviso de cancelamento; usa `CACTUS_PDV_IMPRESSORA_COZINHA`. Reiniciar o PDV (migration V15). Aviso de impressora indisponível visto em 2026-12-31 (`TelasFluxosIT`); falta impressora.
- [x] Comanda de cozinha/bar também na venda direta e no quiosque (`CACTUS_PDV_COMANDA_VENDA=true`; `..._SUBGRUPOS` filtra). Não visto em impressora. Reimpressão da comanda não existe.
- [x] Mercado/varejo: venda em espera (Ctrl+E pausa e retoma; bloqueia o fechamento do caixa). Reiniciar o PDV (migration V16). Coberto por `RetomadaVendaIT`; diálogos de pausar e retomar (com VENCIDA) vistos em 2026-12-31 (`TelasFluxosIT`).
- [x] Varejo: orçamento/pré-venda convertível em venda. Feito: venda em espera (Ctrl+E) vale como pré-venda; orçamento aprovado do ERP importado no caixa (Ctrl+O), reservado no ERP antes de lançar os itens (não vende duas vezes; cupom cancelado devolve na próxima consulta). Limites: orçamento com frete só no ERP; reserva de cupom cancelado só volta quando alguém abre o Ctrl+O naquele banco; venda já fechada e cancelada também devolve. Validade da pré-venda feita em 2026-12-30 (`CACTUS_PDV_PRE_VENDA_VALIDADE_DIAS`, padrão 7, 0 = sem prazo): sai no comprovante e a vencida pede confirmação ao retomar; reempacotar o PDV; lista de pré-vendas vencidas e de orçamentos (ERP simulado) vistas em 2026-12-31; a confirmação da vencida e o comprovante impresso não. 2027-01-01: terminal de balcão sem caixa aberto (F10 ou Ctrl+B lança a pré-venda em comanda; o caixa importa com Ctrl+F12); botão F10 passou a funcionar (pausa/retoma com caixa aberto); reserva de cupom cancelado volta sozinha em até 5 min; orçamento aprovado importado e convertido ao vivo (`VendaAteErpE2EIT`). Reempacotar o PDV. Frete continua só no ERP.
- [x] Varejo: vendedor/comissão (só falta ver o nome impresso no cupom, em impressora). Feito: vendedor por venda (Ctrl+D ou herdado do orçamento), enviado ao ERP, comissão gravada em `venda_pdv` e somada no relatório de comissões. Vendedor por item: Ctrl+Shift+D no item selecionado (ou no último); sem escolha vale o da venda, e a comissão e o relatório seguem o vendedor do item (PDV V23, vendas V18; reiniciar vendas-service e reempacotar o PDV; diálogos de vendedor vistos em 2026-12-31, sem o "0 -" na opção do vendedor da venda). Nome do vendedor no cupom (venda e item, quando difere) feito em 2026-12-30; não visto impresso. `RetomadaVendaIT` passa 4/4 no `cactus_pdv_e2e` (2027-01-01). Estorno proporcional da comissão na devolução parcial feito (reduz a comissão da própria venda, no período da venda), e o texto dos adicionais chega ao ERP e aparece na venda do PDV (vendas V16; reiniciar vendas-service e reempacotar o PDV; não visto na tela).
- [x] 2026-12-29 Mercado/varejo: leve X pague Y e combos no PDV (cadastro em Loja Virtual > Promoções, `/api/v1/sync/ofertas-loja`, loja V58, PDV V22, desconto refeito a cada item incluído/cancelado). Vale só para itens ligados ao cadastro do ERP. Falta: linha com adicionais participa só pelo preço base (2026-12-30, reempacotar o PDV); leve 3 pague 2 visto na tela de venda em 2026-12-31 (total da linha líquido e desconto no resumo); linha de orçamento fica fora de propósito (preço aprovado); conta de mesa/comanda convertida não aplica oferta; nome e valor da oferta no cupom feitos em 2026-12-30 (PDV V25; reempacotar; não visto impresso); cartão do leve X pague Y na vitrine; o PDV atualiza as ofertas só ao abrir a tela.
- [x] Bar: adicionais/opcionais e meio a meio em mesa/comanda (cadastro da loja, variante ligada ao produto do ERP; sync `/api/v1/sync/opcoes-loja`) e couvert (F2 > 7, `CACTUS_PDV_COUVERT_PRODUTO` = código de barras do produto). Reiniciar loja-virtual, sincronizacao e o PDV (V17). Ações da conta, adicionais, couvert e opções por toque vistos em 2026-12-31 (botões "Adicionar/Cancelar" estavam cortados; corrigido); reempacotar o PDV. Venda direta no caixa também pergunta as opções; couvert lançado pelo F2 > 7 fica fora da taxa de serviço (`CACTUS_PDV_COUVERT_TAXA=true` volta a cobrar; V18); bipar item de conta com taxa abre linha nova. Quiosque também pergunta as opções, com botões de toque (2026-12-28; não visto em terminal real). Desconto/acréscimo na venda total preserva a taxa de serviço do cupom importado (V19, reiniciar o PDV). (2026-12-28)
- [x] (corrigido no commit 00d0091b: abre linha nova; coberto por `OpcaoContaPdvIT`) PDV: bipar de novo um produto já importado de conta com taxa de serviço agrupa a linha e descarta o acréscimo rateado nela (anterior a esta entrega; visto em teste).

### Pedidos da loja no PDV (2026-12-28)
- [x] Menu F12 > Pedidos da Loja: pedidos da filial (token de caixa, via `/api/v1/sync/pedidos-loja`), aviso de pedido novo, avançar etapa e imprimir comanda; offline mostra a última lista; não gera venda nem mexe em estoque. Reiniciar seguranca (authority `LOJA_PDV_OPERAR`), loja-virtual, sincronizacao e o PDV. Sem teste ao vivo.
- [x] Cancelar pelo caixa (F8, motivo + autorização de gerente), impressora de cozinha (`CACTUS_PDV_IMPRESSORA_COZINHA`) e impressão automática de pedido novo (`CACTUS_PDV_COMANDA_AUTOMATICA=true`, em um só caixa). Reiniciar loja-virtual, sincronizacao e o PDV. Sem teste ao vivo.
- [x] 2026-12-29 Acerto do dinheiro da entrega: no fechamento do acerto do entregador escolhe-se a conta/caixa do financeiro e o título do pedido em dinheiro é baixado nela (fila da loja, idempotente, V60). A taxa paga ao entregador pode sair de uma conta/caixa escolhida (uma por pedido). Maquininha segue pelo título. Reiniciar loja-virtual e financeiro. Não visto na tela.

### 🔴 Obrigação legal (depende de certificado/NT, não de código só)
- Reforma Tributária IBS/CBS: fase 1 da NF-e entregue e auditada (v1.61, 12/12/2026) e NFC-e do PDV feita (23/12/2026).
  Abertas: CBS 2027, NT do Simples (feita; obrigatória em 01/03/2027, falta o contador), modo Regime Normal da Loja, CST com grupos próprios,
  Imposto Seletivo, SPED e validação real (depende do certificado — ver "Certificado A3 em homologação").
  → seção "Reforma Tributária — IBS/CBS" no histórico.

### Achados da validação ao vivo (2026-12-26)
- [x] Custo: produtos do cadastro ocultam `valorCusto`/`valorCompra` sem CUSTO_CONSULTAR (PUT preserva o gravado; web esconde os campos); clients sincronizacao e agentes ganharam a permissão. Vale após reiniciar segurança e cadastro (segurança primeiro, senão o sync manda custo nulo ao PDV). (2026-12-26)
- Ambiente local sem usuário MySQL para `agentes-service`, `mobile-bff-service` e `producao-service`: provisionar (precisa de root) e validar ao vivo "pergunte ao estoque", tarefas/preferências do mobile e produção/MRP.
- `GET /api/v1/indicadores/producao` responde 500 quando o producao-service está fora; degradar com aviso. Feito 2026-12-28: responde 200 com `aviso` e a tela mostra o alerta. Reiniciar business-intelligence.

### ⏸ Bloqueado por terceiros (parado de propósito)
- Credenciais: Mercado Pago real, Melhor Envio real, SMTP/SES (e-mail transacional, onboarding por e-mail, E1/E2/E3).
- Fiscal: certificado A1 + homologação SEFAZ (NF-e, CT-e, MDF-e, NFC-e reais), decisão do contador NFC-e × NF-e na venda online, layout `CTe.INI`.
- TEF (provedor de cartão) e testes em terminal de quiosque real (A1).
- Servidor Linux real com domínio público (certificado automático) + agendar o backup (`deploy/agendar-backup.sh`). Já validado localmente em 2026-12-15: `docker compose config` válido e imagens construídas: `contabilidade-service` (`Dockerfile.java`), vitrine (`Dockerfile.loja`) e proxy com o ERP web (`Dockerfile.proxy`); falta subir a pilha inteira num servidor real.

### ▶ Pode ser feito agora (ordem sugerida)
- **BYOK de IA (feito 2026-12-23)**: chave de nuvem por empresa cifrada (AES-GCM), CRUD `/api/v1/agentes/credenciais`, roteador e tela "Chave própria de IA". Custo em R$ por modelo (tabela vazia, preenchida pelo admin) e rotação da chave mestra feitos 2026-12-29; variáveis já declaradas no `deploy/` (preencher no `.env` do servidor antes de ligar em prod). Detalhe em `docs/claude/agentes-ia.md`.
- **Agentes de IA (`agentes-service`, Spring AI)** — análise pronta em `docs/claude/agentes-ia.md`; próximo passo AG0 (fundação + Central de Agentes) e AG1 (agente de imagens de produto). Verificar antes se o PDV cacheia imagem de produto offline.
1. CI no GitHub: verde no commit `40a9312` (run 58, 2026-12-17, inclui o job do PDV com Java 25); os runs anteriores foram cancelados pelo cancelamento de runs concorrentes, não por falha. Consulta sem login: `curl https://api.github.com/repos/antonioishac/cactus-erp/actions/runs`.
2. Marca nova: conferida em claro/escuro; o PDV rodando com as imagens novas foi visto em 2026-12-18 (`TelasReaisIT`, tela de login com o logo novo e menu principal). Resolvido.
3. E6 restante: pedido online virar Venda no ERP (saga com fiscal/contábil) e comprador no CRM. Decisões que travam: NFC-e × NF-e na venda online (contador) e base legal LGPD para copiar o comprador da loja para o cadastro do ERP (hoje a loja só guarda o título; consentimento de marketing não existe).
4. E9: mensalidade da loja pronta no backend (2026-12-15, ver `docs/claude/ecommerce-roadmap.md`); tela no ERP web feita (Loja Virtual > Mensalidades); aviso por e-mail ao lojista pronto (gerada e vencida, via fila; envia quando o SMTP estiver configurado); falta cobrança por gateway (credenciais).
5a. Storefront (`cactus-loja-web`, 2026-12-20): SEO (canonical, OG, JSON-LD Product+BreadcrumbList, noindex em busca/filtros), PWA (manifest + ícones gerados), `next/image` (AVIF/WebP), a11y (axe WCAG 2.1 AA sem violações, gaveta com foco preso) e testes (Vitest 12 + Playwright 40 desktop/mobile) FEITOS. Falta: Lighthouse em celular físico/CI estável (TBT oscila com a máquina carregada), service worker offline (PWA hoje só instalável), fonte da loja sem preload (FOUT leve), `h3` dos cartões na listagem pula nível (h1→h3), e `OG image` por produto em tamanho 1200x630.
5. Loja Virtual: próximas sub-fases da Fase 13 e roadmap E0–E10 (`docs/claude/ecommerce-roadmap.md`).
6. Mobile: alertas, histórico no servidor (`mobile-bff-service`) e push em código prontos; falta só ligar num servidor com HTTPS + `deploy/gerar-vapid.sh` e ver chegar num aparelho real (item de servidor, em ⏸).
7. Contabilização automática: concluída (venda do ERP/loja/PDV, compra, baixas, produção, estorno, pendências reprocessáveis); resta a retentativa quando a contabilidade está fora do ar.
8. NF-e: próximas fatias da emissão direta — carta de correção feita (2026-12-15, API + botão/lista na NF-e do ERP web; tela vista no navegador em 2026-12-15 com NF-e temporária: botões, download do DANFE e validação do modal; envio à SEFAZ real não testado); DANF-E simplificado em PDF feito (2026-12-15; o código de barras Code 128 da chave já está nele, decodificado de volta à chave; já tem canhoto, transportador e cálculo do imposto; ver campos abaixo. Campos do Manual no DANF-E (2026-12-26): natureza/tipo de operação, BC ICMS, BC/valor ST, frete/seguro/outras, frete por conta, itens com código/BC/ICMS/IPI/alíquota, dados adicionais, reservado ao fisco e folha X/Y. Data/hora de saída e volumes/peso feitos em 2026-12-28 (`PUT /api/v1/notas-fiscais/{id}/transporte`, V25, XML `dhSaiEnt`/`vol` validado no XSD, só API); fica sem dado no ERP: fatura/duplicatas; falta conferir o leiaute em HML.); interestadual/DIFAL, ST/redução de base e CSOSN com crédito feitos em 2026-12-24 (ver `docs/claude/fiscal-tributario.md`); falta o contador validar e o financeiro cobrar o ICMS-ST (hoje entra só no total da NF-e).
9. Fase 17 Relatórios: rollout concluído; identidade visual com logo da empresa (marca Cactus como padrão) feita em 2026-12-18 nos 23 relatórios + aba "Logo e Relatórios" vista no navegador (ver `docs/claude/relatorios.md`); nada pendente além de novos relatórios sob demanda.
10. Telas ainda não vistas em navegador (`/m` no celular com a nova marca também visto em 2026-12-15; o vale-troca ao concluir devolução já foi visto: modal com opção e aviso ok); NF-e de devolução da loja e troca com novo pedido (o vale-troca de 2026-12-15 cobre o crédito para a próxima compra).

### ▶ PDV: modernização e revisão da sincronização (pedido 2026-12-17)
- [ ] **Produtos do ERP não chegavam ao PDV real (auditado 2026-12-19)** — corrigido no código: adoção por GTIN da massa de teste, padrões de reserva, saldo 0 se o estoque cair, aviso quando a sincronização está desligada (detalhe e provas em `docs/claude/sincronizacao-erp-pdv.md`, "Auditoria"). **Atualização 2026-12-23**: `executar-pdv-sync.cmd` + `sync.env`, indicador visível e "Testar conexão" (F9) entregues no PDV (ver cactus-pdv/CLAUDE.md). **2026-12-23 (rotação autorizada)**: `POST /api/v1/sincronizacao/clientes-loja/{lojaId}/rotacionar-secret` criado no seguranca-service; secret de `loja-1` rotacionado e gravado em `cactus-pdv/sync.env` (ignorado pelo git); pull validado ponta a ponta no schema `cactus_pdv_e2e` (91 produtos, 72 clientes, 6 formas de pagamento). Causa do travamento achada na validação: filtro `desde` do cadastro-base ficava pendurado num processo antigo (resolvido ao reiniciar) — se voltar a dar `request timed out` no pull, reiniciar o cadastro-base-service. **Falta do usuário**: rodar `cactus-pdv\executar-pdv-sync.cmd` no PDV real (o `sync.env` já está preenchido) apontando para o schema real `cactus_pdv` e, antes, ligar/revisar `CACTUS_SYNC_HABILITADO=true` + `CACTUS_SYNC_LOJA_ID/CLIENT_ID/CLIENT_SECRET` (hoje padrão é desligado) e conferir no `cactus_pdv` se o GTIN da massa bate com o do ERP. Produto de prova `SYNC-PROVA-1` (id 95, GTIN 7890000009980) ficou no ERP de desenvolvimento. **2027-01-01**: ciclo completo provado de novo com produto recém-criado (id 111, `PROVA PDV SYNC`): cadastro com 2 faixas e estoque 50 → pull HTTP → `cactus_pdv_e2e` → venda no caixa → RabbitMQ → `vendas` e estoque (saldo 45). O cadastro desce por HTTP; o RabbitMQ é o caminho de volta. Nada quebrado no produto; resta só o passo do usuário no PDV real.
- [x] 2027-01-01 Sincronização PDV → ERP: banco do PDV recriado reiniciava os ids locais e o ERP respondia aceito sem aplicar. Agora o banco novo ganha sufixo próprio no `dispositivoId` (`~xxxxxx`, V27 do PDV; banco que já enviava mantém o nome) e o ERP recusa, com motivo visível no painel do PDV, id de origem repetido com outro conteúdo. No ERP o caixa de um banco recriado vira um terminal novo (conta própria no financeiro). Provado pela fila no `cactus_pdv_e2e`. Perdas anteriores à correção não são recuperadas sozinhas. Falta reiniciar o sincronizacao-service em execução.

- Feito: Java 25, Spring Boot 4.2.0, JavaFX 25.0.5, Flyway (V1-V3), Lombok nas entidades/DTOs mutáveis, records nos DTOs imutáveis, pull com transação por registro (um registro ruim não trava os demais; o cursor só avança sem erro).
- Revisão do ciclo ERP → PDV (achados): (a) FEITO 2026-12-17: o payload manda grupo/subgrupo/tipo; o PDV acha ou cria grupo e subgrupo por nome e casa o tipo por descrição (sem classificação, usa os padrões); o grupo tributário segue padrão (o imposto já vem resolvido nos campos); (b) FEITO 2026-12-17: `GET /api/v1/saldos/alterados` (estoque) → `GET /api/v1/sync/saldos` (cursor próprio, inclusivo) → PDV `SALDO`; o saldo local vira `saldo do ERP + movimentos locais ainda não aceitos` (sem gerar movimento no ledger); testado em `ImportadorSaldoIT` (schema e2e) e `MovimentoEstoqueIntegrationTest`; validado ao vivo em 2026-12-18 (estoque → sincronização, cursor inclusivo; o PDV importa por `ImportadorSaldoIT`); (c) FEITO 2026-12-17: imagens do ERP viram URL em `PRODUTO_IMAGEM.CAMINHO` e o PDV carrega por URL (sem cache em disco: offline mostra a imagem padrão; arquivos locais não são tocados).
- Baixa de estoque na venda: já funciona (ledger local → `ESTOQUE_MOVIMENTO` → fila `estoque.movimento.q`, idempotente por loja+dispositivo+idOrigem; a venda em si não baixa pelo segundo caminho).

- Upload de foto do produto (2026-12-17): FEITO (`POST /api/v1/produtos/imagens/upload` no cadastro-base; modal com envio e prévia). No `deploy/` já está: volume `produto-imagens`, `CACTUS_CADASTRO_URL_PUBLICA=https://$CACTUS_HOST:8081`, entra no `backup.sh`/`restaurar.sh` (`produtos-*.tar.gz`). Sem a URL https pública o PDV não enxerga a foto e a importação da loja (só https público, anti-SSRF) a ignora. Em desenvolvimento (http://localhost) a loja não copia a foto, de propósito.
- Loja virtual E6, fotos na importação do ERP: FEITO 2026-12-17 com proteção SSRF (`BaixadorImagemExterna`); limite conhecido: o IP é conferido antes da conexão, não fixado nela; `hosts-imagem-permitidos` fecha isso.

### ▶ PDV: validação 2026-12-18 (resumo; detalhe no histórico)
- Feito: fluxo de venda e todas as formas de pagamento validados; sincronização nos dois sentidos validada ao vivo (incl. fechamento de caixa, emitente fiscal, incidentes, política por caixa); logs com rotação/máscara + protocolo + diagnóstico (F8); tela Incidentes dos PDVs no ERP; Relatório Z por forma de pagamento; telas antigas (Pdv3/pdv/pdv2) removidas.
- Quando o certificado A1 chegar: seguir `cactus-pdv/CERTIFICADO_NFCE.md` (variáveis, cadeia TLS, homologação → produção).
- Parado de propósito: registro `ESTOQUE_MOVIMENTO` antigo em ERRO (limpar só por reprocessamento pela API, com usuário de gestão); vendas de demonstração com data passada para o dashboard (decisão de dados de demo).

### 🛠 Operacional
- Massa local: `tools/massa-demo/stack.py subir` limita o Hikari a 3 conexões (mín. 1) por serviço, para o `cactus-mysql` (151 conexões) não estourar com ~15 JVMs; só no script local, produção não muda (2026-12-22).
- `npm audit` do ERP web e da vitrine: 0 vulnerabilidades (2026-12-18). Rodar de tempos em tempos.
- ICMS com diferimento (CST 51), CST 30/90 e CSOSN 900 seguem recusados; ST/redução/crédito feitos em 2026-12-24 com fórmulas padrão, a validar com o contador.
- Processos Java em background não sobrevivem a reinício de sessão (usar scripts/`deploy`).
- Schema do PDV: migrations Flyway (`cactus-pdv/src/main/resources/db/migration`, `V4__...`); o app aplica ao subir. Testes só no schema `cactus_pdv_e2e`.

---

# Histórico detalhado (referência; não é a lista de pendências)

Convenção: `[ ]` aberto, `[x]` feito. Datas são de quando o item foi identificado.

## 🔴 CRÍTICO — Reforma Tributária (IBS/CBS/Imposto Seletivo)

**Estado real (atualizado 2026-12-23).** Obrigação legal (NT 2025.002: CRT 3 em produção desde 03/08/2026; Simples sem regime regular: 01/03/2027, Ato Conjunto RFB/CGIBS 7/2026; MEI não informa o grupo). Já feito:
- **Fase 1 da NF-e entregue e auditada na v1.61 (12/12/2026)**: grupo UB/W03, catálogo CST/cClassTrib (18/173, conferido em 15/12), alíquotas 2025/2026, recusa antes de reservar número.
- **NFC-e do PDV com IBS/CBS feita (23/12/2026)**, política "nunca bloquear em 2026" e kill-switch.

**Pendências abertas:** CBS de 2027 (alíquota não confirmada; hoje 2027 → 422); NT do Simples Nacional (NT 2026.005, implementada em 2027-01-02; obrigatória em 01/03/2027; MEI não informa); modo Regime Normal da Loja Virtual (hoje recusa CRT 3); CST com grupos próprios (diferimento, suspensão, monofásica, crédito presumido…); Imposto Seletivo e `vNFTot`/`vItem`; SPED com IBS/CBS; e **validação real contra a SEFAZ, que depende do certificado** (plano: `docs/claude/homologacao-certificado-a3.md`, seção "Certificado A3 em homologação" no fim deste arquivo; uso só em homologação). Detalhamento: seção "Reforma Tributária — IBS/CBS" abaixo e `docs/claude/fiscal-tributario.md`.

## Frontend (cactus-erp-web)

### Funcionais — valem revisitar

- [x] ~~**`RegistrarMovimentoModal` (Estoque)** — `aprovadorId` cru~~ —
      **esclarecido em 2026-09-13, já estava feito**: o campo já é um
      `AsyncSelect` (`useBuscaUsuariosParaSelecao`/`buscarUsuariosParaSelecao`,
      `GET /api/v1/usuarios?busca=X&size=20`), não um `InputNumber` — a
      entrada original do backlog estava desatualizada. Verificado ao vivo
      via `curl` contra o `seguranca-service` real.
- [x] ~~**`ComponenteKitModal` (Estoque)** — nunca validado com submit real**~~
      — **fechado em 2026-09-13**: contrato validado ao vivo via `curl`
      contra o `controle-estoque-service` real — componente adicionado
      (201), componente circular rejeitado (422
      `ESTOQUE_KIT_COMPONENTE_CIRCULAR`), baixa de kit sem saldo rejeitada
      (422 `ESTOQUE_SALDO_INSUFICIENTE`), entrada de estoque + baixa de kit
      com sucesso (204), movimento `SAIDA`/`KIT` cascateado conferido
      (2 unidades = 1 kit × 2 do componente). Sem clique real em navegador
      (sem ferramenta de automação disponível nesta sessão), mas o contrato
      request/response que a UI usa foi exercitado de ponta a ponta.
- [x] ~~**Motor Tributário — sem tela de gerenciamento própria**~~ —
      **feito em 2026-09-13**: `GruposTributariosListPage`/
      `OperacoesFiscaisListPage` (CRUD simples) +
      `ConfiguracaoTributariaFormPage`/`ConfiguracoesTributariasListPage`
      (a célula Grupo×Operação, com `icmsPorUf` gerenciado como lista local
      + modal por UF, PIS/COFINS/IPI como seções do mesmo form) — 3 itens
      novos em `NavConfig.tsx` sob "Cadastro Base". **BUG REAL encontrado e
      corrigido no backend**: `ConfiguracaoTributariaService.listar()`
      ignorava os filtros `grupoTributarioId`/`operacaoFiscalId` e sempre
      chamava `findAll` — nunca detectado antes porque nenhuma UI tinha
      exercitado esses parâmetros. Corrigido com 3 métodos de repositório
      derivados + branch no service; validado ao vivo (filtro por grupo, por
      operação, sem filtro — resultados corretamente escopados nos 3 casos)
      contra o `cadastro-base-service` recompilado/reiniciado.
- [x] ~~**`NavConfig.tsx` — mapeamento módulo→authority nunca conferido**~~ —
      **auditado em 2026-09-13**: toda authority referenciada em
      `NavConfig.tsx` comparada contra o catálogo real (`GET
      /api/v1/funcionalidades?size=200`, ~68 códigos) — nenhum typo/string
      obsoleta encontrado. `LOJA_*`/`SINCRONIZACAO_*` existem no catálogo sem
      entrada no menu — esperado, `loja-virtual-service`/`sincronizacao-service`
      não têm frontend nenhum ainda, não é um gap deste item.
- [x] ~~**GED: integração `entidadeTipo`/`entidadeId` só teórica**~~ —
      **feito em 2026-09-13**: `shared/ui/documentos/DocumentosEntidadeSection.tsx`
      (+ `DocumentoEntidadeUploadModal.tsx`) — seção reaproveitável de
      "Documentos anexados", em `shared/` de propósito (mesmo critério de
      `ProdutoResumoCell`), reaproveitando `useDocumentos`/`useCriarDocumento`/
      `useBaixarUltimaVersao` de `features/ged`. Embutida como nova aba
      "Documentos" em `ProdutoFormPage`/`FornecedorFormPage` — gate de
      "salve o cadastro primeiro" quando `entidadeId` ainda não existe, mesmo
      padrão das sub-abas de Empresa/OsAbertura. `tsc -b`/`oxlint`/`vitest`/
      `vite build` confirmados limpos.
- [x] ~~**Financeiro: desconciliar item já conciliado sem botão na tela**~~ —
      **esclarecido em 2026-10-12, já estava feito**: `ConciliacaoBancariaPage`
      já tem o botão "Desconciliar" por item, dentro da linha expandida de
      cada importação (`ItensImportacaoExpandidos`, só nos itens já
      `conciliado=true`, gate por `CAIXA_MOVIMENTAR`) — a entrada original do
      backlog estava desatualizada, não reconferida depois de implementada.
      (originalmente 2026-09-07, `cactus-erp-web/CLAUDE.md`, Entrega 21)
- [x] ~~**Financeiro: `AplicacoesFinanceirasListPage` sem filtro por conta
      bancária**~~ — **esclarecido em 2026-10-12, já estava feito**: a tela
      já tem o `Select` "Todas as contas" no cabeçalho, igual às outras 3
      listagens do módulo, alimentando `useAplicacoesFinanceiras(contaBancariaId, ...)`
      — a entrada original do backlog estava desatualizada. (originalmente
      2026-09-07, `cactus-erp-web/CLAUDE.md`, Entrega 21)
- [x] ~~**`sincronizacao-service` sem nenhuma tela no `cactus-erp-web`**~~ —
      **fechado em 2026-10-12**: módulo novo `features/sincronizacao/`
      (porta 8087) — `RegistrosSincronizacaoListPage` (filtro status/loja,
      botão "Reprocessar" só em registros `ERRO`, `SINCRONIZACAO_GERENCIAR`),
      `LotesSincronizacaoListPage` (resumo aceito/rejeitado por lote),
      `ClientesLojaListPage` (provisiona o client OAuth2 Client Credentials
      por loja — endpoint vive no **`seguranca-service`**, não no
      `sincronizacao-service`, confirmado por agente de exploração antes de
      codar — `clientSecret` só aparece na resposta de criação, alerta
      explícito na UI de que não será mostrado de novo, com botão copiar).
      Novo item de menu "Sincronização PDV". Validado ao vivo (sem navegador
      disponível — contrato de API via curl, `seguranca-service`+
      `sincronizacao-service` reais, usuário de teste criado via SQL direto e
      removido ao final): listagem de registros/lotes reais, filtro por
      status, reprocessar um registro `ERRO` real virando `RECEBIDO`,
      provisionar/listar client de loja, RBAC confirmado real (`OPERADOR` sem
      `SINCRONIZACAO_GERENCIAR` — 403 real em reprocessar; sem
      `SEGURANCA_GERENCIAR` — 403 real em provisionar client). (2026-09-13,
      achado durante a auditoria de `NavConfig.tsx`; fechado 2026-10-12)
- [x] ~~**Segurança: fluxo de criação de usuário + papel**~~ — **esclarecido
      em 2026-10-12, já estava feito**: `UsuarioFormPage` já tem
      `papelInicialId`/`empresaInicialId` (campos só na criação, fora de
      `UsuarioRequest`, mostrados em `DadosGeraisUsuarioTab`) — ao criar, o
      form chama `atribuirPapelEmpresa` numa chamada avulsa logo depois do
      `POST /usuarios`, antes de navegar pro usuário recém-criado (falha
      nessa chamada avulsa não impede a navegação — o papel pode ser
      atribuído depois pela aba "Papéis por Empresa"). A entrada original do
      backlog estava desatualizada. (originalmente 2026-09-02,
      `cactus-erp-web/CLAUDE.md` item 14)
- [x] ~~Vendas — telas do frontend pendentes~~ — **fechado em 2026-09-06**
      (Entrega 14, `cactus-erp-web/CLAUDE.md`): Vendedores/Perfis de Comissão,
      Condições de Pagamento, Tipos de Nota Fiscal (+Modelo), Orçamentos
      (form+detail com itens+máquina de estados+gerar venda), Vendas
      (form+detail com itens+frete+confirmar/cancelar+comissão), Comissões
      (consulta). Gap real fechado no caminho: `Transportadora` (backend desde
      a Fase 7) também nunca tinha ganhado tela — construída como
      pré-requisito. Achado de arquitetura corrigido antes de testar: item de
      venda copiado de um orçamento nasce sem `depositoId` e só um `PUT`
      dedicado consegue completá-lo — sem isso a venda ficaria travada sem
      conseguir confirmar; `AdicionarItemVendaModal` generalizada pra também
      editar. Validado ao vivo (Playwright, navegador real) fim a fim contra o
      backend real, com verificação cruzada via API (comissão de 5% batendo
      exatamente). **AFV** (`VendedorRota`/`VendedorMeta`) e
      `ComissaoObjetivo` ficam pra uma Fase B (backend já pronto, só falta
      tela — mesmo padrão de faseamento já usado em Estoque), registrados
      abaixo. (2026-09-03, root `CLAUDE.md`, Fase 7; fechado 2026-09-06)
- [x] ~~**Vendas — Fase B do frontend (AFV + Comissão por Objetivo)**~~ —
      **feito (Entrega 18, `cactus-erp-web/CLAUDE.md`, 2026-09-06)**: Rota
      (AFV)/Metas por cliente-período no `VendedorFormPage` (só em modo
      edição); `ComissaoPerfil` ganhou página própria
      (`/vendas/comissao-perfis`, gap real descoberto — só tinha modal
      rápido) com seção de Objetivos de Comissão por produto. Módulo Vendas
      **completo em todas as fases**.
- [x] ~~**Fiscal — telas do frontend pendentes**~~ — **feito (Entrega 15,
      `cactus-erp-web/CLAUDE.md`, 2026-09-06)**: NF-e completa (listagem,
      detalhe, botão "Gerar NF-e" na `VendaDetailPage`, ação "Emitir"), a
      partir de uma venda `CONFIRMADA`.
- [x] ~~**Ordem de Serviço — telas do frontend pendentes**~~ — **feito
      (Entrega 16, `cactus-erp-web/CLAUDE.md`, 2026-09-06)**: Status de OS/
      Tipos de Equipamento (catálogos com CRUD), abrir OS, adicionar
      equipamento/item(peça ou mão de obra)/evolução, aprovar orçamento,
      trocar status (catálogo livre, sem máquina de estados), encerrar.
      Desbloqueia NFS-e (item abaixo).
- [x] ~~**NFS-e — telas do frontend pendentes**~~ — **feito (Entrega 17,
      `cactus-erp-web/CLAUDE.md`, 2026-09-06)**: catálogo de Lista de Serviço
      Municipal (CRUD), botão "Gerar NFS-e" na `OsAberturaDetailPage`
      (desabilitado com tooltip até orçamento aprovado + item de serviço
      existir), listagem/detalhe com ação "Emitir". Validado ao vivo: só o
      item `SERVICO` entra na nota (peças ficam de fora), ISS calculado
      corretamente pela alíquota padrão da lista. Com este item, **todo o
      quarteto NF-e/CT-e/OS/NFS-e do Módulo Comercial está completo no
      frontend**.
- [x] ~~**CT-e — telas do frontend pendentes**~~ — **feito (Entrega 15,
      `cactus-erp-web/CLAUDE.md`, 2026-09-06)**: CT-e completo (listagem,
      detalhe, botão "Gerar CT-e" na `VendaDetailPage` — desabilitado com
      tooltip até a venda ter frete com transportadora definida —, ação
      "Emitir").
- [x] ~~**CRM — telas do frontend pendentes**~~ — **feito (Entrega 19,
      `cactus-erp-web/CLAUDE.md`, 2026-09-06)**: Leads (com
      qualificar/desqualificar/converter), Oportunidades (form + Kanban de
      funil), Atividades/Interações (seções compartilhadas), catálogo de
      Estágios do Funil. Kanban implementado **sem drag-and-drop** (decisão
      deliberada — botão "Mover" + modal, ver detalhe no CLAUDE.md) — item
      novo abaixo registra essa melhoria futura possível. Com este item, o
      **Módulo Comercial inteiro (Vendas/Fiscal/OS/CRM) está completo no
      frontend**.
- [x] ~~**CRM: drag-and-drop real no Kanban de Oportunidades**~~ — **feito em
      2026-09-13**: reverte a decisão original — instalado `@dnd-kit/core`,
      `OportunidadesKanbanPage` ganhou `DndContext`/`useDraggable`/
      `useDroppable`. Arrastar pra uma coluna `ABERTO`/`GANHO` move direto
      (`useMoverEstagioOportunidadeGenerico`, nova mutação com `id` como
      variável em vez de fixado na criação do hook); arrastar pra uma coluna
      `PERDIDO` abre `MoverEstagioModal` já pré-selecionado no estágio
      destino (`motivoPerda` é obrigatório, só o modal coleta esse dado — o
      drop nunca pula essa validação). Botão "Mover" mantido como fallback
      explícito. `PointerSensor` com `activationConstraint.distance: 8` pra
      não conflitar com o clique de navegar pro detalhe do card.
- [x] ~~**CRM: resolução de nome pra `vendedorId`/`responsavelId`/`usuarioId`**~~
      — **esclarecido em 2026-09-13, já estava feito**: `ResumoCells.tsx`
      já tinha `VendedorResumoCell` (resolução em 2 hops, vendas-service→
      cadastro-base-service) e `UsuarioResumoCell` (reaproveita `GET
      /usuarios/{id}`, já existente desde a Entrega 10 — nenhum endpoint
      novo foi necessário no `seguranca-service`), usadas em
      `AtividadesSection`/`InteracoesSection`; `LeadFormPage`/
      `OportunidadeFormPage` já resolvem `vendedorId` via `Select` com nome
      (`useVendedoresComNome`); `AdicionarAtividadeModal` já usa
      `AsyncSelect` pra `responsavelId`. A entrada original do backlog
      estava desatualizada. Único gap real encontrado: `VendedorResumoCell`
      não era usado em nenhuma listagem — adicionada coluna "Vendedor" em
      `LeadsListPage`/`OportunidadesListPage`.
- [x] ~~**Financeiro — telas do frontend, Fase A**~~ — **feito em 2026-09-07**
      (Entrega 20, `cactus-erp-web/CLAUDE.md`): Contas a Receber/Contas a
      Pagar (título avulso/parcelado via Segmented, baixa, estorno,
      cancelar, renegociar, atualizar classificação), catálogos (Natureza
      Financeira/Tipo de Documento) e Configuração Financeira (multa/juros
      por atraso). Faseamento confirmado com o usuário antes de codar
      (`AskUserQuestion`) — módulo grande demais (16 controllers) pra uma
      entrega só. **BUG REAL corrigido**: `getValueProps` de `DatePicker`
      aplicado por engano num `<Input type="date">` nativo (`dataBaixa`/
      `descontoAte`) deixava o campo silenciosamente vazio ao pré-preencher.
      Validado ao vivo fim a fim (avulso+parcelado, baixa parcial+total,
      estorno, cancelamento, renegociação, RBAC OPERADOR real — `LANCAR`
      sim/`GERENCIAR` não, 403 real). Zero erro de console.
- [x] ~~**Financeiro — telas do frontend, Fase B**~~ — **feito em 2026-09-07**
      (Entrega 21, `cactus-erp-web/CLAUDE.md`): Caixa e Bancos (CRUD completo
      de `ContaBancaria`), Cheques emitidos/recebidos (compensar/descontar/
      depositar/devolver), Tesouraria (transferência entre contas, aplicação/
      resgate, posição de caixa consolidada), Relatório de Fluxo de Caixa
      (projetado, dia/mês), Conciliação Bancária (upload de extrato OFX +
      conciliação automática/manual + gerar ajuste), EDI Bancário (gerar
      remessa CNAB 240 + baixar `.rem`, importar retorno CNAB 240 com
      resultado item a item). 10 telas + 12 modais novos, submenu
      "Financeiro" com 14 itens. Validado ao vivo em 3 sessões de navegador
      independentes — saldo de conta bancária conferido exato via API após
      uma cadeia real de 7 operações (R$1.045,00 batendo com o cálculo
      manual). Duas investigações de "bug" concluídas como problema do
      script de teste, não do produto (detalhado no `CLAUDE.md`). Com isso,
      **o módulo Financeiro está completo em todas as fases no frontend** —
      não resta módulo de negócio do backend sem tela no `cactus-erp-web`.
      Pendências pequenas registradas: desconciliar item já conciliado sem
      botão na tela (API pronta); Aplicações Financeiras sem filtro por
      conta bancária (as outras 3 telas do módulo têm). (root `CLAUDE.md`,
      seção `financeiro-service`)
- [x] ~~**Financeiro — Tesouraria** (transferência entre contas próprias +
      aplicação/resgate financeiro + posição de caixa consolidada)~~ —
      **feito em 2026-09-07**: `TransferenciaBancaria` (débito/crédito
      atômico entre 2 contas, sem estado "em trânsito" — simplificação
      deliberada, sem liquidação bancária real por trás), `AplicacaoFinanceira`
      (CDB/POUPANCA/FUNDO/TESOURO_DIRETO/OUTRO, rendimento pode ser negativo),
      `GET /tesouraria/posicao-caixa` (saldo consolidado por tipo de conta).
      Validado ao vivo fim a fim (transferência, resgate com ganho e com
      perda, posição de caixa batendo com soma manual, RBAC OPERADOR real).
      Reaproveita `CAIXA_CONSULTAR`/`CAIXA_MOVIMENTAR` já seedados, sem RBAC
      novo. (root `CLAUDE.md`, seção "financeiro-service — Tesouraria")
- [x] ~~**Financeiro — Conciliação Bancária** (import de extrato OFX +
      matching automático/manual contra `MovimentoCaixaBanco`)~~ — **feito em
      2026-09-07**: `OfxParser` (OFX 1.x/SGML, upload manual — decidido com o
      usuário, sem integração com API/Open Finance de banco parceiro que não
      temos), dedup por `fitId`, `conciliarAutomatico` (match por
      direção+valor exato+tolerância de 3 dias, só quando há exatamente 1
      candidato), `conciliarManual`/`desconciliar` (override do operador),
      `gerarAjuste` (cria `MovimentoCaixaBanco` real a partir de linha do
      extrato sem lançamento correspondente — tarifa/rendimento não
      lançado). Validado ao vivo fim a fim com arquivo OFX sintético — saldo
      da conta bateu exatamente com o `LEDGERBAL` do próprio arquivo de
      teste. Reaproveita `CAIXA_CONSULTAR`/`CAIXA_MOVIMENTAR`, sem RBAC novo.
      **Transparência registrada**: parser nunca testado contra arquivo real
      de nenhum banco brasileiro específico, só contra OFX sintético com o
      layout oficial da especificação. (root `CLAUDE.md`, seção
      "financeiro-service — Conciliação Bancária")
- [x] ~~**Financeiro — EDI Bancário (última sub-fase do backend do módulo
      financeiro)**~~ — feito e validado ao vivo em 2026-09-07: geração de
      remessa CNAB 240 (registro de boleto em carteira de cobrança) e leitura
      de retorno CNAB 240 (baixa automática por nosso número), só CNAB 240
      (CNAB 400 fora de escopo, decidido com o usuário). Fecha os 7 itens
      originais do módulo financeiro pedidos pelo usuário. **BUG REAL
      encontrado e corrigido**: toda baixa automática via retorno travava
      50s e falhava com "Lock wait timeout exceeded" — `importarRetorno`
      envolvia o loop inteiro numa `@Transactional`, e o `INSERT` de
      `retorno_bancario` (FK pra `conta_bancaria`) tomava um lock
      compartilhado na linha pai que colidia com o lock exclusivo que a
      baixa (transação `REQUIRES_NEW` aninhada) precisava na mesma linha —
      autotravamento que o MySQL não detecta como deadlock. Corrigido
      removendo o `@Transactional` do método externo. (root `CLAUDE.md`,
      seção "financeiro-service — EDI Bancário")
- [x] ~~**Loja Virtual: reserva de estoque real (dois carrinhos concorrentes
      disputando o mesmo estoque)**~~ — **fechado em 2026-09-12**:
      `VarianteProdutoLoja.estoqueReservado` (+ `estoqueDisponivel` derivado),
      lock pessimista (`buscarParaAtualizarEstoque`, mesmo critério de
      `ContaBancariaRepository#buscarParaAtualizarSaldo`), `CarrinhoService`
      reserva/ajusta/libera de verdade em adicionar/atualizar/remover item,
      `PedidoService#confirmarPagamento` debita físico e libera reserva na
      mesma chamada, `cancelar` decide pela situação anterior (libera reserva
      se `AGUARDANDO_PAGAMENTO`, devolve estoque físico se já `PAGO`/
      `EM_SEPARACAO`). Novo `POST /carrinhos/{token}/abandonar` (sinal
      explícito) + `CarrinhoExpiracaoService` (`@Scheduled`, libera carrinho
      `ABERTO` inativo há mais de 30min — rede de segurança pra aba fechada
      sem aviso). Validado ao vivo contra o banco real: 2 carrinhos
      concorrentes (1º reserva 3, 2º rejeitado em 7/aceito em 6 — exatamente
      o disponível), ajuste de quantidade, remoção, abandono idempotente,
      pagamento debitando físico+liberando reserva, cancelamento pós-pagamento
      devolvendo estoque, cancelamento pré-pagamento só liberando reserva,
      guard contra reduzir estoque manualmente abaixo do reservado. O job de
      expiração liberou de verdade um carrinho leftover de sessão anterior —
      confirma a rede de segurança contra dado real, não só cenário fabricado.
      (2026-09-04, root `CLAUDE.md`, Fase 13; fechado 2026-09-12, seção
      "Fase 13, sub-fase 4")
- [ ] **Loja Virtual — próximas sub-fases (Fase 13, seguintes à sub-fase 4)**:
      `loja-virtual-service` tem hoje catálogo (Loja/Categoria/Atributo/
      Produto/Variante) + carrinho/checkout/pedido (público via token de
      carrinho, pedido atrás de RBAC admin-only, reserva de estoque real) +
      emissão de NFC-e (Simples Nacional, via `fiscal-service`). Faltam:
      integração com gateway de pagamento real (nenhum avaliado ainda —
      Mercado Pago/PagSeguro/Stripe/Cielo são candidatos — hoje
      `confirmar-pagamento` é ação manual/webhook-ready sem gateway plugado),
      cálculo de frete automático, fluxo de devolução/reembolso, seção de
      pagamento (`pag001`) no INI da NFC-e (`Pedido.formaPagamento` ainda não
      mapeia pro código `tPag` da SEFAZ), regime tributário normal na NFC-e
      (só Simples Nacional/CSOSN hoje), notificação de mudança de situação do
      pedido/expiração de carrinho (e-mail/SMS), portal de acompanhamento pro
      cliente final, admin self-service por lojista (login do próprio lojista
      na própria conta — admin da PLATAFORMA, staff Cactus, já tem frontend
      completo desde 2026-10-11/12, ver `cactus-erp-web/CLAUDE.md` Entrega 22:
      Lojas/Categorias/Atributos/Produtos/Variantes/Pedidos), modo canal
      (sincronização de catálogo com um `cadastro-base-service` de cliente que
      já tem o Cactus ERP completo). (2026-09-04, root `CLAUDE.md`, Fase 13;
      atualizado 2026-10-12)
      - [x] 2026-12-20 Admin self-service do lojista (d309300): painel com tema e prévia, páginas/menus, promoções e frete. Bloco acima segue aberto pelo restante (gateway, NF-e/devoluções, SaaS).

- [x] 2026-12-28 Delivery: preço por dia/horário (happy hour) e combos (`/api/v1/ofertas`, tela em Loja Virtual > Promoções, app e site; loja migration V55). Preço sempre do servidor e revisto no carrinho e no checkout; combo vira desconto no pedido e soma com cupom até o subtotal. Item com opção obrigatória (2026-12-30): site e app levam à tela do produto para escolher as opções e adicionam os demais; o desconto entra sozinho (site visto em 2026-12-31 em desktop e celular: combo com opção obrigatória fecha no carrinho e checkout; corrigida rolagem horizontal no produto e carrinho do celular. App não visto; gerar APK). Combos no balcão: feitos no PDV (ver "leve X pague Y e combos no PDV").
- [x] 2026-12-28 Loja: ordenação, filtros, facetas e "maior desconto" da vitrine usam o preço vigente (preço por horário).
- [x] 2026-12-28 Loja: "Leve também" no carrinho do site e do app (`GET /vitrine/{sub}/leve-tambem`).
- [x] 2026-12-28 App: favoritos no aparelho e seção "Mais pedidos" no início (o site já tinha os dois). SEO do site conferido, sem lacuna nova.
- [ ] **E-COMMERCE completo integrado ao ERP (Fase 13 em diante)** (2026-12-13) — análise e roadmap em
      `docs/claude/ecommerce-roadmap.md`. O backend base existe (catálogo/carrinho/pedido/reserva/NFC-e), mas
      **não há vitrine pública, gateway de pagamento, frete, notificações nem sync com o ERP**. MVP vendável = E0..E5.
      - [ ] **E0 (ALTA)** documento fiscal da venda online: NF-e 55 para venda interestadual PRONTA em 2026-12-24 atrás de `CACTUS_FISCAL_LOJA_NFE_INTERESTADUAL` (desligada); falta o contador validar, o checkout gravar o IBGE do município e botão no web.
      - [ ] E1 Pagamentos: `GatewayPagamento` + simulador + Mercado Pago (PIX/cartão/boleto), webhook assinado/idempotente, reembolso.
      - [ ] E2 Frete (simulador, regras próprias, bairro, retirada e peso/dimensão prontos; falta só Melhor Envio no sandbox e etiqueta/rastreio): `ProvedorFrete` + simulador + Melhor Envio (cotação/etiqueta/rastreio), regras próprias, retirada na loja, peso/dimensão por variante.
      - [ ] E3 Notificações transacionais por e-mail (depois WhatsApp), templates por loja.
      - [x] E4 Storefront Next.js (`cactus-loja-web`): home, categoria+facetas, produto, carrinho, checkout, conta, rastreio, tema white label, domínio. Feito em 2026-12-22 (commits 4010c9e, c49d6d1, 6b2c6ec): tema por loja, `/tema` público, domínio próprio canônico; DNS/TLS no deploy segue pendente.
      - [x] E5 Painel do lojista self-service (login por loja).
      - [ ] E6 Modo canal: sync ERP↔loja (catálogo/preço/estoque; pedido → Venda via saga; financeiro/fiscal/contábil). Programado o que não depende de decisão; falta só copiar o comprador para o CRM (base legal LGPD) e o documento fiscal (E0).
      - [x] 2026-12-14 E7 devolução do pedido inteiro + estorno (ver linhas abaixo; troca e parcial pendentes).
      - [ ] E7 restante: NF-e de devolução e de troca (decisão fiscal). Troca pronta (2027-01-01, loja V62): outra variante do mesmo produto e mesmo preço de tabela; reserva na aprovação, saída ao receber a original (no ERP em modo canal), sem estorno, fora dos descontos de faturamento e fidelidade; site, painel e guia. Padrões adotados: sem cobrança de diferença; a Venda do ERP continua com o produto original. App de delivery não oferece troca. E8 concluído, com moderação prévia opcional de avaliações (2027-01-01).
      - [ ] E9 Plataforma SaaS (planos, cobrança, onboarding, LGPD). E10 Marketplaces + app mobile do lojista.
      Decisões confirmadas (2026-12-13): Mercado Pago, Melhor Envio, Next.js, e-mail antes de WhatsApp; pendente: NF-e×NFC-e (contador). Backlog — não iniciar antes de esvaziar a fila corrente.

- [x] **M1 — painel do administrador no celular** (2026-12-14): PWA em `/m` (Hoje, Financeiro, Estoque), só leitura,
      sem BFF. Falta testar em aparelho físico (depende de HTTPS no deploy).
- [x] **E6 vínculo em lote** variante × produto do ERP por GTIN/SKU (2026-12-14). Falta no E6: cliente da loja no CRM.
- [ ] **A1 quiosque** — primeira fatia feita (2026-12-14, `CACTUS_PDV_QUIOSQUE=true`). Flag de idade feita (2026-12-17: `produto.exige_verificacao_idade` no ERP V15, vai no sync, `PRODUTO.EXIGE_VERIFICACAO_IDADE` no PDV V4, o quiosque chama o atendente; a lista de subgrupos continua valendo). A2 primeira fatia feita (2026-12-18): cada liberação pedida ao atendente (idade, remover item, cancelar compra, sair do modo) grava `PDV_INTERVENCAO` (V7: motivo, tipo, quem liberou, tempo de espera, cupom); o rastro sobe ao ERP como `INTERVENCAO_PDV` (validado ao vivo em `ValidacaoSincronizacaoPdvIT`; consulta em `GET /api/v1/sync/intervencoes-pdv` e tela "Intervenções dos quiosques" em Sincronização PDV, vistas ao vivo em 2026-12-18); estação de supervisão feita em 2027-01-01 (F12 > Autoatendimento em outro terminal da loja, mesmo banco: avisa, libera ou nega com senha de gerente; o diálogo do quiosque fecha sozinho; PDV V26; reempacotar o PDV). Falta: testar em terminal com Produto sem código de barras por toque no quiosque (cartões com preço, pesa na balança, mesmas restrições) pronto (2026-12-28; até 60 itens; abas por grupo e foto nos cartões (PRODUTO_GRUPO e PRODUTO_IMAGEM locais); catálogo por toque e opções vistos em 2026-12-31; sem foto e em terminal real ainda não).
      leitor/balança/impressora/TEF. CPF na nota e cancelamento por
      inatividade prontos (2026-12-14).
- [ ] **M2/M3** — feito (2026-12-14/15): reposição, estoque parado, aba Alertas, anomalias (operadores, falta de caixa, estoque negativo, preço abaixo da média), NF-e rejeitada, sincronização parada e limiares configuráveis; central de alertas no ERP e aviso do navegador a cada 5 min. Histórico no servidor pronto (2026-12-16, `mobile-bff-service`, sino do ERP web com aba Histórico; ver `docs/claude/mobile-e-autoatendimento.md`). Push com o sistema fechado pronto em código (2026-12-16, RFC 8291/8292 verificadas por teste); falta ligar num servidor com HTTPS + `deploy/gerar-vapid.sh` e ver chegar num aparelho real. Coletor no servidor feito (INO-01): só falta o servidor e o aparelho (terceiros).
- [x] **Mobile do administrador, módulo inteligente e PDV de autoatendimento** (2026-12-13): análise em
      `docs/claude/mobile-e-autoatendimento.md`; M1–M3 e A1/A2 implementados (linhas acima e INO/MOB abaixo).
      O que resta depende de servidor com HTTPS, aparelho/terminal real e provedor TEF.

### Cosméticos / baixa prioridade

- [x] Favicon da aba: `public/favicon.svg` agora é a foto real (recorte circular
      da `cactus-logo.jpg`, embutida em data URI). **Pendente**: os PNGs
      (`favicon-16/32/48`, `apple-touch-icon`, `icon-192/512`) ainda são a marca
      desenhada à mão — sem ferramenta de imagem (sharp/PIL) no ambiente pra
      regerá-los; afeta Safari/iOS/manifest. (2026-12-13)
- [x] Dark mode completo (2026-12-13): `src/app/theme/{themeMode,themeStore,antdTheme}.ts`,
      toggle claro/escuro/sistema no cabeçalho, sem flash (script inline no
      `index.html`), cores hardcoded migradas para tokens. **Pendente**: revisão
      visual página a página no escuro (não verificada em navegador) e
      `DashboardPage`/`PlaceholderKpiCard` ainda usam cores decorativas fixas nos ícones.
- [x] ~~Code-splitting por rota~~ — **feito (2026-12-13)**: ~137 rotas com `React.lazy` no
      `AppRouter` + `Suspense` com fallback em `AppLayout` + `manualChunks` no `vite.config.ts`
      (vendor-react, vendor-antd, vendor-antd-icons, vendor). Build: `index` 70 kB (gzip 18 kB) e
      ~190 chunks de página; os vendors somam ~1,6 MB (antd 708 kB, vendor 832 kB) e continuam
      carregados na entrada — o ganho é no código da aplicação e no cache entre deploys, não no
      peso do antd. Não verificado em navegador (sem automação nesta sessão). Original: bundle de
      produção já passa de 1.8MB
      (majoritariamente antd); revisitar quando os módulos de negócio
      adicionarem peso real. (`cactus-erp-web/CLAUDE.md` item 6)
- [x] Geração de tipos via OpenAPI — **feito em 2026-12-13**: `npm run gen:api [serviço]`
      (`scripts/gerar-api.mjs`, `openapi-typescript@7` via npx — não é dependência porque o peer dele
      pede TypeScript 5.x e o projeto usa 6) gerou `src/shared/api/generated/<serviço>.d.ts` dos 13
      serviços de negócio (sincronização fica de fora: sem tela). `scripts/gerar-contratos.py
      <serviço> <features...>` gera `contrato.<serviço>.ts`: checagem em compilação dos tipos
      `*Request` (manual atribuível ao do backend) e `*Response` (todo campo lido existe na resposta —
      só presença, o springdoc não marca campos de resposta como obrigatórios) escritos à mão.
      ~330 contratos, todos passam; prova negativa feita. Único drift: `BaixaRequest` do backend tem
      `chequeEmitidoId`/`chequeRecebidoId` opcionais que a tela de baixa não expõe. Os `.d.ts` ficam
      versionados; regenerar com os serviços no ar (um por vez basta) e rodar `tsc -b`. Não faz parte
      do CI (precisa dos serviços de pé). Migrar os tipos manuais para os gerados é opcional.
- [x] **Fase 6-B — Fechar os 7 gaps de push PDV→ERP (Sangria/Suprimento/
      Fiado/Caixa/Conferência/Venda/Devolução), agora que vendas-service e
      financeiro-service existem** — reavaliação completa feita em
      2026-09-27 (pedido do usuário: "entender e deixar no backlog como
      vamos realizar a sincronização"), verificada lendo o código real
      (entidades/campos/enums), não por suposição — resultado detalhado em
      `FASE6_SINCRONIZACAO_PDV.md`, seção "2.3-bis Reavaliação (2026-09-27)".
      Resumo, em ordem de esforço crescente:
      1. **Sangria/Suprimento** (fácil) → `financeiro-service.MovimentoCaixaBanco`
         com `ContaBancaria.tipo=CAIXA_INTERNO` (já existe, feito sem o PDV em
         mente mas serve) — falta só adicionar valores novos no enum fechado
         `OrigemMovimentoCaixa` e decidir a granularidade da conta (ver item 4).
      2. **Fiado** (fácil) → `financeiro-service.ContaReceber`/`BaixaContaReceber`
         — `clienteId` já é referência solta, encaixe natural (tipo C=crédito
         gera título novo, tipo P=pagamento gera baixa) — falta só um valor
         novo no `origemTipo` da `ContaReceber`.
      3. **Conferência de Caixa** (médio, decisão pendente) — não vira
         entidade nova em `financeiro-service`; proposta é só gerar um
         `AJUSTE` (enum já existe) quando o valor contado divergir do
         esperado, mantendo o resto só na auditoria do
         `sincronizacao-service` — precisa confirmar com o usuário antes de
         codar.
      4. **Abertura/fechamento de caixa (`PDV_MOVIMENTO`)** (médio, decisão
         pendente) — tecnicamente cabe na mesma base de Caixa/Bancos, mas
         precisa decidir granularidade: 1 `ContaBancaria` por loja (mistura
         saldo de terminais diferentes) ou 1 por terminal físico (mais
         correto, mais registros pra manter).
      5. **Venda do PDV (`PDV_VENDA_CABECALHO`/`_DETALHE`)** (difícil, achado
         real) — `vendas-service.VendaCabecalho` foi desenhado pra venda
         B2B/atacado, não pra balcão: `vendedor` é FK obrigatória exigindo
         um `Vendedor` cadastrado por operador de caixa (com `colaboradorId`
         único), `condicoesPagamento` obrigatória não faz sentido pra "pago
         à vista", `notaFiscalTipo` obrigatória precisa resolver pra NFC-e.
         Não é bloqueio definitivo, mas exige ou sintetizar registros
         "genéricos de balcão" no import ou relaxar essas 3 colunas pra
         nullable (mudança de schema não trivial).
      6. **Total por tipo de pagamento (`PDV_TOTAL_TIPO_PAGAMENTO`)** (difícil,
         achado novo) — depende do item 5 primeiro, e mesmo assim
         `VendaCabecalho.formaPagamentoId` só aceita 1 forma de pagamento
         por venda (`Long` único, não coleção) — o PDV já suporta pagamento
         fracionado (várias formas na mesma venda), então precisaria de uma
         entidade nova (`VendaTotalPagamento` ou similar) que não existe
         hoje.
      7. **Devolução (`PDV_DEVOLUCAO`)** (sem destino ainda) — `VendaService
         #cancelar` só permite cancelar em `RASCUNHO`; devolução pós-venda
         confirmada continua "fora de escopo" desde a Fase 7, sem nenhum
         destino no ERP.
      **Atualização (2026-10-24): itens 1, 2, 3 e 4 feitos**, validados ao
      vivo. Sangria, suprimento, abertura de caixa, conferência de caixa e
      fiado chegam ao `financeiro-service` (ver `FASE6_SINCRONIZACAO_PDV.md`,
      seção "12. Fase 6-B"). Decisões confirmadas com o usuário: uma conta
      `CAIXA_INTERNO` por terminal e conferência vira ajuste da diferença.
      **Itens 5, 6 e 7 também feitos (2026-10-24)** — `VendaPdv` própria,
      pagamento fracionado e devolução (seção 13 do FASE6). Os 7 gaps estão
      fechados. Pendências novas que sobraram:
      - [~] Recebíveis de cartão/PIX das vendas do PDV — implementado no backend (2026-12-13).
            **Validado ao vivo contra MySQL em 2026-12-13**: V8 (vendas) e V10 (financeiro)
            aplicadas, `ddl-auto=validate` passou, e via HTTP com token real no financeiro:
            geração de 5 parcelas (crédito 3x de 100,01 = 33,34+33,34+33,33 vencendo D+30/60/90,
            taxa 2,5% = 0,83+0,83+0,84, débito D+1, PIX D+0), reenvio idempotente (0 geradas,
            5 existentes), listagem por venda, baixa (200) e baixa repetida recusada (409),
            estorno (5 cancelados) e estorno repetido (0), 401 sem token. Dados de teste e usuário
            temporário removidos. **Caminho completo validado ao vivo (2026-12-13)**: migration TEF
            aplicada num schema de teste `cactus_pdv_e2e` (cópia da estrutura real; o `cactus_pdv`
            real continua sem ela); `MontadorPayloadErp` gerou o payload de uma venda com crédito 3x
            + débito + PIX a partir do MySQL real (teste opt-in `MontadorPayloadErpBancoRealTest`,
            env `PDV_E2E_SCHEMA`); enviado por `POST /api/v1/sync/lotes` (client credentials da loja;
            403 ao enviar para outra loja) → RabbitMQ → vendas-service → financeiro: 5 recebíveis
            corretos, `tefTransacaoId` número→texto OK, reenvio do lote sem duplicar, cancelamento
            (`CANCELAMENTO_VENDA_PDV`) cancelou as 5 parcelas. Dados de teste removidos.
            **Teste de integração automatizado (2026-12-13)**: `RecebivelCartaoIntegrationTest` (Testcontainers MySQL, 5 casos: centavos na última parcela 33,34/33,34/33,33, idempotência, 8 envios simultâneos → todos 200 e 3 linhas, estorno 2→0, 403 sem authority); fixa em CI o que foi validado à mão abaixo.
            **RBAC e concorrência validados ao vivo (2026-12-13)**: OPERADOR (tem CONSULTAR/LANCAR)
            lista e gera, mas recebe 403 ao criar taxa (GERENCIAR). 10 envios simultâneos da mesma
            venda expuseram um bug real: o UNIQUE protegia o dinheiro (3 linhas), mas 9 chamadas
            recebiam 409; corrigido em `PdvRecebivelController.gerar` (repete uma vez em nova
            transação e responde idempotente) e revalidado: 0 erros, 3 parcelas.
            **Ainda não validado**: PDV real (telas JavaFX/simulador gravando as linhas — a venda foi
            semeada por SQL), migration TEF no `cactus_pdv` real.
            `vendas-service` aceita `autorizacao/bandeira/parcelas/
            tefTransacaoId` por pagamento (migration V8) e chama `financeiro-service`
            (`POST /pdv/vendas/recebiveis` e `/estorno`): um recebível por parcela (crédito
            30d×n, débito D+1, PIX D+0), taxa por empresa×bandeira×modalidade
            (`/taxas-adquirencia`, default 0), idempotência (dispositivo, tefTransacaoId, parcela),
            estorno no cancelamento da venda; consulta/baixa/conciliação em `/recebiveis-cartao`
            (migration financeiro V10).
            Verificado por teste unitário (Mockito, sem banco): parcelamento, centavos na última
            parcela, taxa HALF_UP, idempotência, estorno, payload antigo sem campos TEF.
            (V8/V10, `ddl-auto=validate`, Specifications, controllers e fluxo fila -> vendas ->
            financeiro: validados ao vivo, ver acima.) **Contabilização feita (2026-12-13)**: evento
            `RECEBIVEL_CARTAO_BAIXADO` (valor = líquido recebido, principal = bruto, desconto = taxa
            de adquirência, juros = excesso); a regra por empresa é configurada na tela de regras
            (ex.: D banco TOTAL / D despesa de taxa DESCONTO / C cartões a receber PRINCIPAL + C
            receita JUROS e MULTA — a prova de partida dobrada exige crédito para todos os
            componentes). Validado ao vivo: baixa de 100,00 com taxa 3% → D 97,00 + D 3,00 / C 100,00,
            balanceado. **Sem regra ativa cadastrada o motor responde 422
            `REGRA_CONTABILIZACAO_NAO_ENCONTRADA`; o hook do financeiro só loga o aviso e a baixa
            segue normalmente** (o lançamento contábil não é gerado até a regra existir).
            Estorno de recebível já recebido não estorna o lançamento contábil nem o movimento da
            conta (depende de decisão de negócio). [baixa com `contaBancariaId` agora lança ENTRADA no saldo da conta
            (origem `RECEBIVEL_CARTAO`), validado ao vivo 2026-12-13: saldo 1000→1050, baixa repetida
            409 sem mexer no saldo],
            estorno de recebível já RECEBIDO apenas marca CANCELADO (sem tratar a devolução).
            Lado PDV (2026-12-13): `MontadorPayloadErp.venda` já envia `autorizacao/bandeira/
            parcelas/tefTransacaoId` por pagamento (nulos sem TEF); `MontadorPayloadErpPagamentoTefTest`
            (3 casos, JdbcTemplate stub) cobre com/sem TEF e estorno. Envio PDV -> ERP validado ao vivo
            com schema de teste (ver acima); migration do PDV ainda não aplicada no `cactus_pdv` real.
            Tela no frontend (2026-12-13): `cactus-erp-web` ganhou "Recebíveis de Cartão" (filtros,
            totais da página, Baixar, Conciliar) e "Taxas de Adquirência" (CRUD) no menu Financeiro;
            tsc/oxlint/vitest/build limpos, **não validada em navegador nem contra o serviço ao vivo**.
      - [x] ~~Relatórios de vendas somarem `VendaPdv`~~ — feito (2026-10-25):
            "Vendas por período" e "Produtos mais vendidos" passam a juntar B2B +
            PDV, com filtro de canal (ver `FASE6_SINCRONIZACAO_PDV.md`, seção 14).
      - [x] ~~KPIs de venda no BI~~ — feito (2026-10-25): faturamento diário e
            ticket médio por empresa × canal (B2B + PDV), tela BI > Faturamento.
      - [x] ~~BI de vendas por dimensão~~ — feito (2026-12-13): faturamento por
            vendedor/produto/forma de pagamento e comparativo com período anterior
            (`/api/v1/indicadores/faturamento/*`, migration V3 `faturamento_dimensao_diario`;
            endpoints validados ao vivo, 200). Tela BI > Faturamento por dimensão feita
            (2026-12-13, `/bi/faturamento-dimensao`, abas + comparar). Falta rodar o ETL
            com dados reais.
      - [x] ~~Estorno contábil~~ — feito (2026-12-13): `POST /api/v1/contabilizacao/eventos/estorno`
            (idempotente) + hook no estorno de baixa (receber/pagar) e no cancelamento de
            venda; validado ao vivo (baixa #38 → lançamento inverso balanceado, reenvio
            devolve o mesmo). Hook de venda fica inerte enquanto `cancelar` só vale em RASCUNHO.
      - [x] ~~Relatório de OS: filtro de cabeçalho `Empresa: #id`; idem `pessoaId` (financeiro), `empresaId` (BI) e `depositoId`~~ — feito (2026-12-13), ver item "PDF/Excel dos relatórios mostram `#id`" na seção de relatórios.
      - [x] ~~Cancelamento de venda do PDV já sincronizada~~ — feito (2026-10-25):
            cancelamento de venda finalizada no PDV (com evento de cancelamento da
            NFC-e) + tipo `CANCELAMENTO_VENDA_PDV` no ERP (ver
            `FASE6_SINCRONIZACAO_PDV.md`, seção 15).
      - [x] ~~Cliente de sincronização do PDV, fatia 1 (pull)~~ — feito (2026-10-25):
            cadastros do ERP chegam ao PDV com vínculo `ID_ERP` (ver
            `FASE6_SINCRONIZACAO_PDV.md`, seção 16).
      - [x] ~~Cliente de sincronização do PDV, fatia 2 (envio PDV → ERP)~~ — feito
            (2026-10-25): outbox local + envio dos 9 tipos de operação, validado ponta a
            ponta (ver `FASE6_SINCRONIZACAO_PDV.md`, seção 17). Sincronização PDV ↔ ERP
            funcionando nos dois sentidos.
      - [x] ~~Tela no PDV para a fila de envio~~ — feito (2026-10-25): F12 → Sincronização
            (ver `FASE6_SINCRONIZACAO_PDV.md`, seção 19).
      - [x] ~~Terminal identificado só pelo id local~~ — feito (2026-10-25): a conta do
            terminal no financeiro é única por empresa + dispositivo + terminal, e a
            criação dela é segura contra corrida (ver `FASE6_SINCRONIZACAO_PDV.md`, seção 18).
      - [x] ~~Filtro por dispositivo em "Vendas do PDV"~~ — feito (2026-12-13):
            `GET /api/v1/vendas-pdv?pdvDispositivoId=` + `GET /vendas-pdv/terminais` (vendas-service,
            índice `idx_venda_pdv_terminal` na V7); tela com selects de dispositivo e terminal
            (terminal dependente do dispositivo, chave empresa + dispositivo + terminal).
      - [x] Pull: imagens de produto chegam por URL (2026-12-17). [ ] Tabelas
            de preço (o PDV não tem tabela para elas) ainda não chegam ao PDV.
      - [x] Pull: grupo/subgrupo/tipo agora vêm no payload (2026-12-17); só o grupo tributário
            segue o padrão (o imposto já vem resolvido). Antes: produto
            novo usava os padrões `cactus.pdv.sync.produto.*`. Mandar no payload quando
            o PDV precisar classificar por grupo vindo do ERP.
      - [ ] Cancelamento de SAT/MF-e no PDV (só NFC-e implementado; SAT/MF-e
            autorizado é recusado com mensagem, caminho é a devolução).
      - [ ] Cancelamento da NFC-e nunca exercitado contra ACBr/SEFAZ real (mesmo
            bloqueio de certificado de produção da emissão).
      Pendências pequenas que sobraram:
      - [x] ~~Motivo de `ERRO` vindo da DLQ é genérico~~ — feito (2026-10-24): o `DlqListener` lê o header
            `x-exception-message`. Texto original:
            o motivo real (ex: pagamento de fiado maior que a dívida) fica só no
            log do financeiro. Ler o header `x-exception-message` que o
            `RepublishMessageRecoverer` já grava e gravar no `motivoErro`.
      - [x] ~~Erro de negócio determinístico passa pelas 5 tentativas~~ — feito (2026-10-24), estoque e
            financeiro. Texto original: Erro de negócio determinístico (como o pagamento maior que a
            dívida) passa pelas 5 tentativas antes de ir pra DLQ, sem ganho
            nenhum. Não retentar `BusinessException`.
      **Próximo passo sugerido (original)**: atacar os itens 1-2 primeiro (baixo
      esforço, alto valor — fecham 3 dos 7 gaps originais), depois voltar
      pro usuário com as decisões de modelagem pendentes (itens 3-4) antes
      de encarar os dois mais difíceis (5-7). (2026-09-27, `FASE6_SINCRONIZACAO_PDV.md`)

- [x] **Fase 15 — SPED Fiscal (EFD ICMS/IPI) + EFD Contribuições (extensão do
      `fiscal-service`)** — feita por completo e validada ao vivo em
      2026-09-20. Blocos 0/C/D/E (EFD ICMS/IPI) e 0/A/C/M (EFD Contribuições),
      sem entidade de domínio nova, só camada de layout
      (`SpedFiscalIcmsIpiExportService`/`SpedContribuicoesExportService` +
      `SpedFiscalController`, `GET /api/v1/sped/efd-icms-ipi`/`efd-contribuicoes`,
      `FISCAL_CONSULTAR`). 2 bugs reais autocorrigidos antes de compilar
      (C190/D190 com ordem de campo trocada via `List<String>` frágil — fix:
      records tipados `LinhaAnaliticaIcms`/`LinhaApuracaoContribuicao`; Bloco M
      com `M600` de abertura duplicado e `M990` por seção em vez de único pro
      bloco inteiro). Ver detalhamento completo no root `CLAUDE.md`, ROADMAP
      REVISADO, entrada da Fase 15. **Gap identificado, não fechado, registrado
      como próximo item**: Blocos G/H/K (ICMS/IPI) e D/F/P (Contribuições) fora
      de escopo por falta de fonte de dado; `MOTIVO_DESONERACAO_ICMS`/
      `CODIGO_BENEFICIO_FISCAL` (presentes no `view_sped_nfe_detalhe` do fenix)
      não capturados em `NotaFiscalEletronicaItem` — auditoria de campo contra
      o layout oficial completo da EFD ainda não feita, só o recorte prático
      usado nesta fase.
- [x] ~~**Fase 16 — MDF-e (extensão do `fiscal-service`)**~~ — **backend feito
      (2026-10-24)**, ver root `CLAUDE.md`. Pendências que sobraram:
      - [x] ~~Encerramento e cancelamento~~ — feito (2026-10-24), ver root
            `CLAUDE.md`. Sobrou: encerramento automático (job) de MDF-e
            esquecido aberto, e um alerta de "MDF-e autorizado há mais de X
            dias sem encerrar".
      - [ ] Viagem interestadual (percurso por UF), reboque, múltiplos
            condutores, seguro de carga, `tpRod`/`tpCar` configuráveis (hoje
            fixos 06/02).
      - [ ] Emissão real via ACBr nunca exercitada (mesmo bloqueio de
            certificado das Fases 8/9/11); layout `MDFe.INI` não conferido
            contra um INI de referência nem contra ACBr real.
      - [x] ~~Frontend (`cactus-erp-web`): telas de MDF-e~~ — feito (Entrega
            24, 2026-10-24).
      - [x] ~~Endpoint de "CT-e disponíveis para manifesto"~~ — feito
            (2026-10-24): `GET /mdfes/ctes-disponiveis?empresaId=`, o seletor
            deixou de filtrar no cliente.
- [ ] 🔴 **CRÍTICO — Reforma Tributária (IBS/CBS/Imposto Seletivo) — motor
      tributário desatualizado, já é exigência legal VENCIDA, não mais risco
      futuro** — ver resumo no topo deste arquivo, seção "🔴 CRÍTICO". —
      achado crítico pesquisado em 2026-09-13: Nota Técnica 2025.002 tornou os
      campos de IBS/CBS obrigatórios em produção na NF-e/NFC-e desde
      03/ago/2026 pro Regime Normal (Simples Nacional/MEI entra em
      04/jan/2027). Modelo bem mais rico que o `IcmsPorUf`/`Pis`/`Cofins`/`Ipi`
      atuais — novo Grupo `UB` no XML (`CST` próprio do IBS/CBS, `cClassTrib`,
      subgrupos `IBSUF`/`IBSMun`/`CBS`, tributação monofásica, ZFM/ALC,
      transferência de crédito). **Decisão confirmada com o usuário**: não
      entra na leva de Contábil/SPED/MDF-e (Fases 14-16) — fica registrada
      aqui como fase própria futura, exigindo uma rodada de pesquisa dedicada
      e mais profunda (campo-a-campo de cada subgrupo) antes de qualquer
      código, pra não modelar tributo real "no chute". (2026-09-13, root
      `CLAUDE.md`, ANÁLISE: MÓDULO CONTÁBIL E FISCAL)
- [x] **Contabilização automática (motor de regras por evento de negócio)**, sub-fase 2 da
      Fase 14: motor, rateio, hooks de venda/compra/baixa/produção, estorno e tela (dez/2026).
      Fechado em 2026-12-31 com a venda do PDV (`PDV_VENDA_FATURADA`, devolução e cancelamento) e as
      **pendências de contabilização** (evento recusado fica guardado e é reprocessável em
      Contabilidade > Pendências). Detalhe e decisões em `docs/claude/fiscal-tributario.md`.
- [x] 2026-12-31 Contabilização não se perde mais com o contabilidade-service fora do ar: outbox
      transacional `outbox_contabil` em vendas (V22), financeiro (V16) e compras (V13), e reenvio
      agendado na produção (V12). Detalhe em `docs/claude/fiscal-tributario.md`.
- [ ] Contabilização, restos: reiniciar vendas e financeiro (jars atuais respondem 404 em
      `/api/v1/envios-contabeis`) e a produção; expurgo das linhas `ENVIADO` antigas da `outbox_contabil` (feito em 2027-01-02: diário, `cactus.outbox-contabil.retencao-dias`=90; vale após rebuild de vendas, compras e financeiro)
      (mexe em `common`). Eventos perdidos antes de 2026-12-31 (vendas/compras/financeiro) e vendas do
      PDV anteriores à data não são refeitos.
- [x] 2027-01-01 Tela Contabilidade > Envios à Contabilidade (vendas, financeiro e compras, com reenvio);
      vista no navegador junto com Pendências e os Pagamentos do pedido da loja (Compras e reenvio OK).
- [x] ~~`mvn compile -am` falha no reactor inteiro~~ — reverificado em 2026-09-03
      (`mvn -q compile` na raiz do monorepo, 9 módulos incluindo o novo
      `vendas-service`): reactor inteiro compila limpo, exit 0. Já não
      reproduz — o BOM do `spring-retry` deve ter sido resolvido em alguma
      passada anterior sem nota explícita, ou o achado original era pontual
      a uma combinação de módulos específica. (originalmente 2026-08-31, root
      `CLAUDE.md`, seção CORS)
- [x] ~~`PedidoCompraService.adicionarItem` (gestao-compras-service) — mesmo bug
      de "id null na resposta do POST" já corrigido em `vendas-service`~~ —
      confirmado e corrigido em 2026-09-03: `PedidoCompraService.adicionarItem`,
      `CotacaoCompraService.adicionarItem` e `RecebimentoCompraService.processarItem`
      tinham o mesmo padrão (`pai.getItens().add(item)` sem `itemRepository.save(item)`
      explícito — `GenerationType.IDENTITY` só atribui o id no `INSERT` de
      verdade, não no `add()` a uma coleção de um pai já gerenciado). Corrigido
      nos 3 lugares (criados `FornecedorCotacaoItemRepository`/
      `RecebimentoCompraItemRepository`, que não existiam), validado ao vivo
      nos 3 endpoints (`POST /pedidos/{id}/itens`, `POST /cotacoes/{id}/fornecedores/{id}/itens`,
      `POST /recebimentos`) — todos voltam com `id` real agora.
      `RequisicaoCompraService.criar` foi checado e **não** tem o bug (pai novo
      + save único do agregado, não pai-já-gerenciado + add posterior — mesmo
      padrão que `VendaService.gerarAPartirDeOrcamento` no vendas-service, que
      também está correto). (2026-09-03, root `CLAUDE.md`, Fase 7)
- [x] ~~Financeiro / Contas a Receber — módulo inexistente~~ — **fechado em
      2026-09-05**: novo `financeiro-service` (Contas a Receber/Contas a
      Pagar + Baixa, ledger append-only), com integração REAL —
      `VendaService#confirmar` (vendas-service) gera 1 `ContaReceber` por
      parcela via `FinanceiroClient`, idempotente por `vendaId`. Validado ao
      vivo fim a fim (venda de R$100 em 3 parcelas → contas geradas com
      vencimentos e valores corretos → baixa parcial/total → cancelamento →
      RBAC). `ContaPagar` só `MANUAL` nesta fase — geração automática a
      partir do `gestao-compras-service` **continua em aberto**, registrada
      abaixo. (2026-09-03, root `CLAUDE.md`, ANÁLISE: MÓDULO COMERCIAL;
      fechado 2026-09-05, seção `financeiro-service`)
- [x] ~~`financeiro-service`: geração automática de `ContaPagar` a partir de
      compras confirmadas no `gestao-compras-service`~~ — **fechado em
      2026-09-05**: `PedidoCompraService.atualizarSituacaoAposRecebimento`
      agora chama `POST /contas-pagar/gerar-de-compra` (novo
      `FinanceiroClient`, mesmo padrão de `EstoqueClient`) na primeira vez que
      o pedido vira `RECEBIDO_TOTAL` — 1 `ContaPagar` por parcela, usando
      `quantidadeParcelas`/`diaPrimeiroVencimento`/`intervaloEntreParcelas`/
      `diaFixoParcela` do próprio pedido quando informados, ou 1 parcela única
      com vencimento em `dataPrevisaoPagamento` (ou `dataPedido+30d`) quando
      não. Idempotente por `pedidoCompraId` (409 numa segunda chamada).
      **2 bugs reais encontrados e corrigidos na validação ao vivo**: (1) o
      mesmo bug de builder `RestClient.Builder` singleton compartilhado já
      corrigido no `vendas-service` ao integrar com o `financeiro-service`
      (`FinanceiroClient`, ver `CLAUDE.md`, seção `financeiro-service`) existia
      também em `gestao-compras-service.EstoqueClientConfig` — só não tinha se
      manifestado ainda por só ter 1 destino até agora; corrigido ao adicionar
      o segundo destino (`financeiro-service`), builder fresco por bean; (2)
      `ContaPagarService.gerarDeCompra` montava `numeroDocumento` como
      "Pedido de compra #14 - Parcela 1" (33 caracteres) contra uma coluna
      `VARCHAR(30)` — `DataIntegrityViolationException` real (`Data too long`)
      na primeira tentativa ao vivo. Corrigido encurtando pro mesmo formato
      compacto que `ContaReceberService` já usa pro lado de venda
      ("Compra #14 - Parcela 1"). Validado ao vivo fim a fim (2 cenários):
      pedido de R$50 em 2 parcelas (dia 15 + intervalo 30) → recebido total →
      2 `ContaPagar` de R$25 geradas com vencimento 20/09 e 20/10 corretos →
      segunda chamada pro mesmo pedido rejeitada (409); pedido de R$12 sem
      parcelamento com `dataPrevisaoPagamento=25/09` → recebido total → 1
      `ContaPagar` de R$12 com vencimento 25/09 — confirma o fallback de
      parcela única. Transação confirmada atômica: a 1ª tentativa (antes do
      fix do `numeroDocumento`) falhou dentro do `financeiro-service`, e o
      `RecebimentoCompra`/mudança de situação do pedido no
      `gestao-compras-service` fizeram rollback completo (pedido continuou
      `ENVIADO`, sem recebimento nenhum persistido) — sem estado inconsistente
      entre os dois serviços. (2026-09-05, root `CLAUDE.md`, seção
      `financeiro-service`; fechado 2026-09-05)
- [x] ~~`financeiro-service`: estorno de baixa (cancelamento de título com
      baixa já registrada é bloqueado, exigiria esse fluxo)~~ — **fechado em
      2026-09-05**: `BaixaContaReceber`/`BaixaContaPagar` ganharam
      `estornado`/`dataEstorno`/`motivoEstorno` (`V2__estorno_baixa.sql`,
      linha original nunca apagada/alterada — mesma imutabilidade de
      `EstoqueMovimento`/`DocumentoVersao`); `POST .../baixas/{baixaId}/estornar`
      (`FINANCEIRO_LANCAR`) recalcula `valorPago`/`valorSaldo`/`situacao` a
      partir das baixas NÃO estornadas; `cancelar` mudou de "rejeita se tem
      baixa" pra "rejeita se tem baixa ATIVA" — com tudo estornado, o
      cancelamento passa a ser aceito de verdade. Validado ao vivo nos 2 lados
      (`ContaReceber`/`ContaPagar`): título com 2 baixas quitando → cancelar
      rejeitado (409) → estornar as 2 → recomputado pra `ABERTA`/saldo cheio →
      cancelar aceito → segundo estorno da mesma baixa rejeitado (409,
      idempotência) → RBAC OPERADOR real (200 registrar/estornar via
      `FINANCEIRO_LANCAR`, 403 real em cancelar via `FINANCEIRO_GERENCIAR`).
      (2026-09-05, root `CLAUDE.md`, seção `financeiro-service`; fechado 2026-09-05)
- [x] ~~`financeiro-service`: juros/multa por atraso calculados automaticamente
      (hoje só `vencido` é sinalizado, sem cobrança de juros)~~ — **fechado em
      2026-09-05**: `ConfiguracaoFinanceiroEmpresa` (get-or-default por
      empresa, `GET/PUT /configuracao-financeiro/empresa/{id}`) +
      `diasAtraso`/`valorMulta`/`valorJuros`/`valorAtualizado` calculados a
      cada leitura em `ContaReceberResponse`/`ContaPagarResponse` (nunca
      persistidos, mesmo espírito de `vencido`). Simplificação deliberada:
      `registrarBaixa` continua validando contra `valorSaldo` (o principal),
      não `valorAtualizado` — cobrar a penalidade de verdade fica pra quando
      um fluxo de renegociação existir; hoje é só informativo. Validado ao
      vivo nos 2 lados: título vencido há 10 dias sem config (zerado) →
      configurada 2%+0,10%/dia → recalculado corretamente (R$20 multa + R$10
      juros sobre R$1.000) → título futuro com tudo zerado → baixa pelo saldo
      original aceita → RBAC OPERADOR real (200 consulta, 403 real
      gerenciar). (2026-09-05, root `CLAUDE.md`, seção `financeiro-service`;
      fechado 2026-09-05)
- [x] ~~`financeiro-service`: relatório de fluxo de caixa~~ — **fechado em
      2026-09-05**: `GET /api/v1/relatorios/fluxo-caixa` — soma `valorSaldo`
      de títulos `ABERTA`/`PARCIAL` (fluxo projetado, não realizado) por
      dia/mês, com `saldoAcumulado` corrido. Sem snapshot persistido,
      calculado sob demanda (mesmo critério de `CurvaAbcService` no
      controle-estoque-service). Validado ao vivo: agrupamento `MES` com dado
      de teste real batendo exatamente com o cálculo manual (3 períodos,
      saldo acumulado conferido período a período); agrupamento `DIA`
      confirmado numa janela mais estreita; RBAC OPERADOR real (200,
      `FINANCEIRO_CONSULTAR`). (2026-09-05, root `CLAUDE.md`, seção
      `financeiro-service`; fechado 2026-09-05)
- [x] ~~**`financeiro-service`: conciliação bancária**~~ — superado, feito de
      fato em 2026-09-07 via upload manual de arquivo OFX (decisão do
      usuário) em vez de integração com API/Open Finance de banco parceiro —
      ver item já fechado na seção Frontend acima ("Financeiro — Conciliação
      Bancária"). Com **EDI Bancário** também fechado na mesma data, não
      resta nenhum item de backend nesta lista — só o frontend do módulo
      financeiro inteiro (ver item "Financeiro — telas do frontend
      pendentes" acima). (2026-09-05, root `CLAUDE.md`, seção
      `financeiro-service`; superado 2026-09-07)
- [ ] **`fiscal-service`: NF-e transmitida direto à SEFAZ (wmixvideo/nfe), nunca
      exercitada contra a SEFAZ real** (2026-10-31) — o XML assinado já passa no
      XSD oficial em teste unitário; faltam o certificado A1 de homologação, a
      cadeia TLS gerada por `GeradorCadeiaCertificados` e uma rodada ao vivo
      (autorização, rejeições, duplicidade 204 + consulta). Flyway V10 já
      aplicado no MySQL local (2026-10-31). Ver `docs/claude/fiscal-tributario.md`,
      EMISSÃO DIRETA À SEFAZ.
- [x] **Operacional: `DB_PASSWORD` global colide entre cactus-pdv e ERP**
      (2026-10-31) — a máquina tem `DB_PASSWORD` definida (senha do MySQL usada
      pelo cactus-pdv), e todo serviço do ERP lê a mesma variável como senha do
      próprio usuário (`cactus_<serviço>_app`), então sobe com "Access denied".
      Contorno: `DB_PASSWORD=cactus_<serviço>_local` no processo. Correção
      sugerida: variável por serviço (ex.: `CACTUS_FISCAL_DB_PASSWORD`) nos
      `application.yml` do ERP.
- [x] **NF-e: forma de pagamento da venda → `tPag` da SEFAZ** (2026-10-31) — hoje
      **Feito em 2026-12-12**: `tPag` vem de `forma_pagamento.codigo_pagamento_nfce` (99 quando ausente/desconhecido). NFC-e da Loja Virtual ainda sem `pag001`.
      vai um `detPag` único com `tPag=99` no valor da nota.
- [ ] **NF-e: próximas fatias da emissão direta** (2026-10-31; cancelamento e
      inutilização feitos em 2026-11-01; carta de correção feita em 2026-12-15: `POST/GET /api/v1/notas-fiscais/{id}/cartas-correcao`, V14, só API) — DANF-E: feito em 2026-12-23 (canhoto no topo, chave formatada + Code 128C, IE/endereço do destinatário, quadro de impostos, transportador, protocolo; falta só conferir o leiaute contra o Manual do DANFE com uma nota autorizada em HML; Campos do Manual no DANF-E (2026-12-26): natureza/tipo de operação, BC ICMS, BC/valor ST, frete/seguro/outras, frete por conta, itens com código/BC/ICMS/IPI/alíquota, dados adicionais, reservado ao fisco e folha X/Y. Data/hora de saída e volumes/peso feitos em 2026-12-28 (`PUT /api/v1/notas-fiscais/{id}/transporte`, V25, XML `dhSaiEnt`/`vol` validado no XSD, só API); fica sem dado no ERP: fatura/duplicatas; falta conferir o leiaute em HML. NF-e não tem QR Code; DANFCE da NFC-e é outro documento); catálogo de rejeições cStat feito (A3-08: `GET /api/v1/catalogo-rejeicoes-sefaz`, campo `orientacao` nos responses de NF-e/inutilização/CC-e),
      operação interestadual (CFOP 6xxx/DIFAL), CST com ST/redução de base e CSOSN
      com crédito; depois NFC-e, CT-e e MDF-e pela mesma biblioteca.
- [x] **NF-e cancelada trava a venda** (2026-11-01) — `uk_nota_fiscal_venda`
      **Feito em 2026-12-12**: migration V12 troca a unique por índice comum; nova NF-e só quando todas as anteriores estão CANCELADA/REJEITADA. Aviso ao vendas-service feito em 2026-12-29 (`PUT/DELETE /api/v1/vendas/{id}/nfe-cancelada`, vendas V19, alerta na tela da venda; falha é retentada pelo "Reprocessar" da nota; a venda não é cancelada). Sem teste ao vivo.
      (unique em `venda_id`) e `existsByVendaId` impedem gerar uma NF-e nova para a
      mesma venda depois do cancelamento. Decidir a regra (permitir nova NF-e só
      quando todas as anteriores estão CANCELADA/REJEITADA?) antes de mexer na
      constraint. Também: o vendas-service não é avisado do cancelamento.
- [x] **Cancelamento/inutilização: casos de retorno ainda não tratados**
      **Feito em 2026-12-12**: 573 reconcilia por consulta da chave (marca CANCELADA); 155 grava `avisoSefaz` no response.
      (2026-11-01) — duplicidade de evento (573) após resposta perdida é tratada como
      rejeição (a nota continua AUTORIZADA localmente embora cancelada na SEFAZ:
      reconciliar por consulta da chave); cancelamento extemporâneo (155) é aceito
      sem nenhum aviso adicional ao usuário.
- [ ] **`fiscal-service`: emissão real via ACBr Monitor nunca foi testada
      (NF-e, NFS-e, CT-e e agora NFC-e)** — `POST /notas-fiscais/{id}/emitir`,
      `POST /notas-servico/{id}/emitir`, `POST /ctes/{id}/emitir` e
      `POST /notas-consumidor/{id}/emitir` compilam e estão com o protocolo
      TCP portado de um cliente já validado (`cactus-pdv.AcbrMonitorClient`),
      mas nenhum comando (`NFE.CriarEnviarNFe`/`NFSe.AdicionarRPS`+
      `NFSe.EnviarLoteRPS`/`CTE.CriarEnviarCTe`) foi disparado de verdade contra o
      `ACBrMonitor.exe` local em nenhuma sessão — decisão do usuário, porque
      o `ACBrMonitor.ini` deste ambiente tem um certificado que parece ser de
      produção (`Ambiente=1`). Reconfirmado em 2026-09-04 (Fases 11 e 13):
      usuário ainda não tem o certificado de homologação/teste. **NFC-e é a
      exceção de confiança** — `NfceIniBuilder` é portado do layout NFCe.INI
      que o próprio `cactus-pdv` já testou manualmente contra um
      ACBrMonitorPLUS real (2026-08-22), então quando o certificado existir
      é o candidato mais seguro pra validar primeiro. Antes de testar de
      verdade: confirmar com o usuário se o ambiente pode ser trocado pra
      Homologação (`Ambiente=2`) com segurança, ou usar um certificado de
      teste à parte. (2026-09-03, root `CLAUDE.md`, Fase 8; reconfirmado
      2026-09-04, Fases 11 e 13)
- [x] ~~**`fiscal-service`/`cadastro-base-service`: numeração de NF-e pode
      "pular" em caso de falha após reservar**~~ — **feito em 2026-09-13**:
      terceira aplicação do `common.saga.SagaOrchestrator`. Compensação
      DELIBERADAMENTE diferente das duas aplicações anteriores — não tenta
      reverter/decrementar o número reservado (risco de colisão com reserva
      concorrente + a legislação já exige inutilização formal, não reuso
      silencioso); em vez disso registra o gap como consultável, novo
      `NumeroFiscalPulado` (ledger append-only) no cadastro-base-service.
      Validado ao vivo: caminho feliz (saga `CONCLUIDA`, número reservado e
      usado) e caminho de falha+compensação (produto inexistente → saga
      `COMPENSADA` → linha real criada em `NumeroFiscalPulado` → contador
      permanece incrementado, número intencionalmente pulado, nenhuma NF-e
      persistida). Mesmo gap existe em CT-e/NFC-e, não aplicado nesta
      rodada (fora do escopo original do item). Com isso, os 3 gaps
      originais de "chamada síncrona sem saga" (vendas/compras/fiscal) estão
      todos fechados. (2026-09-03, root `CLAUDE.md`, Fase 8; candidato de
      saga registrado 2026-09-12; fechado 2026-09-13, seção "Padrão Saga
      orquestrada — terceira aplicação")
- [x] ~~**Padrão Saga orquestrada — mecanismo genérico + piloto**~~ — **feito
      em 2026-09-12**: `common.saga` (`SagaStep`/`SagaAuditor`/
      `SagaOrchestrator`, orquestração — não coreografia, sem
      `saga-orchestrator-service` novo) aplicado como piloto em
      `vendas-service.VendaService#confirmar` (débito de estoque por item +
      geração de contas a receber, com compensação real via
      `EstoqueClient#registrarEntrada`/`FinanceiroClient#estornarContasDeVenda`
      em caso de falha no meio). Trilha de auditoria `SagaExecucao`/
      `SagaExecucaoPasso` consultável em `GET /api/v1/sagas`. **BUG REAL
      corrigido**: a auditoria inicialmente vivia na mesma transação de
      `confirmar` — quando a saga falhava e a exceção original era relançada,
      o rollback do Spring apagava também os registros de auditoria (exatamente
      o caso que mais precisa deles); corrigido com `SagaAuditoriaService`
      (`REQUIRES_NEW` por método). Validado ao vivo: caminho feliz (saga
      `CONCLUIDA`) e caminho de falha+compensação (saga `COMPENSADA`, estoque
      debitado e depois revertido líquido zero, venda permaneceu `RASCUNHO`).
      **Próximos candidatos, não aplicados nesta rodada**: numeração de NF-e
      (item acima) e `gestao-compras-service.RecebimentoCompraService`
      (mesma classe de gap — débito de estoque por item sem compensação).
      (2026-09-12, root `CLAUDE.md`, seção "Padrão Saga orquestrada")
- [x] ~~**`gestao-compras-service.RecebimentoCompraService`: aplicar
      `common.saga.SagaOrchestrator`**~~ — **feito em 2026-09-13**: mesmo
      mecanismo do `common.saga`, segundo consumidor real (confirma que o
      desenho generaliza sem ajuste). N passos "dar-entrada-estoque-item-X"
      + 1 passo condicional "gerar-contas-a-pagar" (só quando o recebimento
      completa o pedido), com compensação real (`EstoqueClient#registrarSaida`/
      `FinanceiroClient#estornarContasDeCompra`, este espelhando
      `ContaReceberService#estornarPorVenda` do lado financeiro). Exigiu
      dividir `PedidoCompraService.atualizarSituacaoAposRecebimento` (mutação
      local + chamada cross-serviço acopladas) em duas responsabilidades
      separadas. Nenhum bug novo (diferente da 1ª aplicação, que achou o bug
      do `REQUIRES_NEW`) — replicado 1:1 do `vendas-service`. Validado ao vivo:
      caminho feliz (saga `CONCLUIDA`, pedido completa, `ContaPagar` gerada) e
      caminho de falha+compensação (409 determinístico forçado, saga
      `COMPENSADA`, estoque líquido zero, pedido permaneceu `ENVIADO` sem
      corromper nem a mutação local nem a remota). (2026-09-12, root
      `CLAUDE.md`, seção "Padrão Saga orquestrada"; fechado 2026-09-13, seção
      "segunda aplicação em gestao-compras-service")
- [x] **`fiscal-service`: sequência de comando ACBr pra NFS-e confirmada por
      completo** — `NotaFiscalServicoService#emitir` agora chama os 2
      comandos do fluxo (`NFSe.AdicionarRPS` adiciona o RPS ao lote,
      `NFSe.EnviarLoteRPS("cNumLote",2)` transmite em modo Lote Síncrono e
      devolve o resultado da autorização na mesma chamada) — o segundo
      comando, que antes não tinha assinatura confirmada, foi confirmado via
      pesquisa direta em `acbr.sourceforge.io/ACBrMonitor/NFSeEnviarLoteRPS.html`
      (2026-09-05). `emitir` agora marca `AUTORIZADA`/`REJEITADA` a partir do
      retorno real do segundo comando, não mais `ENVIADA` sem aguardar
      autorização. **O que continua incerto, registrado à parte**: o
      detalhamento campo-a-campo do `NFSe.INI` (seções `[IdentificacaoRps]`/
      `[Prestador]`/`[Tomador]`/serviço) ainda é inferência a partir do padrão
      de `NfeIniBuilder`/`cactus-pdv`, não uma transcrição de um `.ini` de
      referência lido na íntegra — ver Javadoc de `NfseIniBuilder`. Nunca
      chamado ao vivo contra o `ACBrMonitor.exe` real (mesma decisão de
      segurança da Fase 8, e a seção `[NFSe]` do `.ini` local nem está
      configurada) — esse bloqueio permanece até o certificado de
      homologação existir. (2026-09-03, root `CLAUDE.md`, Fase 9; comando
      confirmado e implementado 2026-09-05)
- [ ] **`fiscal-service`: layout campo-a-campo do `CTe.INI` não confirmado
      contra instância real** — diferente do comando em si (`CTE.CriarEnviarCTe`,
      confirmado por pesquisa direta na doc do ACBr, alta confiança, mesma
      família do `NFE.CriarEnviarNFe`), o detalhamento de cada seção do INI
      (nomes exatos de subseção pra `toma`/`ICMS` conforme o regime) foi
      levantado por pesquisa geral, sem confirmação real — ver Javadoc de
      `CteIniBuilder`. Simples Nacional (`ICMSSN`) não implementado, só regime
      normal. Resolver junto do item de emissão real acima quando o
      certificado existir. (2026-09-04, root `CLAUDE.md`, Fase 11)
- [x] **`fiscal-service`: avaliar trocar NFe/CT-e de ACBr pra biblioteca Java
      nativa `swconsultoria` (`java-nfe`/`java-cte`)** — **decidido (2026-10-31)**:
      a migração começou pela NF-e com `wmixvideo/nfe` (cobre também CT-e/MDF-e
      numa biblioteca só), não swconsultoria; motivos em
      `docs/claude/fiscal-tributario.md`. Texto original: — levantamento completo
      já feito e registrado em `ANALISE_SWCONSULTORIA_VS_ACBR.md` (raiz do
      repo), com fontes reais (GitHub/Maven Central), não decidido/implementado
      ainda — usuário pediu pra deixar em backlog pra avaliar depois. Resumo:
      `java-nfe` (NFe/NFCe/CCe) e `java-cte` (CT-e) são bibliotecas Java puras
      (falam direto com a SEFAZ via SOAP, sem precisar do `ACBrMonitor.exe`
      externo), maduras e ativamente mantidas (CT-e atualizado em mar/2026,
      já cobrem IBS/CBS da Reforma Tributária — gap que hoje é risco aberto no
      motor tributário) — troca de NFe/CT-e no `fiscal-service` seria **sem
      custo de regressão** (nenhum dos dois nunca emitiu de verdade, bloqueio
      de certificado). `java-mdfe` está abandonado desde 2019, não usar. Não
      existe equivalente da família pra NFS-e/SAT — continuam só ACBr.
      **Recomendação registrada no documento**: não mexer no `cactus-pdv`
      (NFCe via ACBr lá já é produção validada) — só avaliar pro
      `fiscal-service`. 3 perguntas em aberto no documento (seção 8): migração
      futura do `cactus-pdv`, tratamento de MDF-e, e se a NFC-e do
      `fiscal-service`/`loja-virtual-service` também migra ou fica no builder
      ACBr atual. (2026-09-06, `ANALISE_SWCONSULTORIA_VS_ACBR.md`)
- [x] **Fase 17 — Módulo de Relatórios: rollout pros demais serviços +
      integração com o frontend** —
      fundação (`common.report`, JasperReports 6.21.4 + `JRMapCollectionDataSource`),
      piloto (`controle-estoque-service`, export PDF/Excel da Curva ABC) e
      `vendas-service` (vendas por período/vendedor/cliente, produtos mais
      vendidos, comissões por vendedor) já feitos e validados ao vivo (ver
      ANÁLISE: MÓDULO DE RELATÓRIOS no root `CLAUDE.md`). **`financeiro-service`
      feito no backend em 2026-10-01** (export do Fluxo de Caixa + relatório
      novo de Títulos em Aberto a Receber/Pagar, validado ao vivo e conferido
      visualmente). **Integração com o frontend feita (2026-10-01)** para os
      8 relatórios existentes (Curva ABC, Fluxo de Caixa, Títulos em Aberto, 3
      de Vendas), com telas novas `/financeiro/titulos-em-aberto` e
      `/vendas/relatorios`, validadas em navegador real. Os 6 templates foram
      renderizados e conferidos visualmente; corrigidos PDF vazio sem página,
      "TOTAL null", filtro cortado no cabeçalho e números colados na borda (ver
      root `CLAUDE.md`). **`contabilidade-service` feito no backend em
      2026-10-10** (export de Balancete em paisagem + Razão em retrato,
      validado ao vivo e conferido visualmente nos 2 templates — sem bug
      encontrado nesta rodada, já nascendo com todas as convenções fixadas
      nas fases anteriores). Achado técnico generalizado em
      `common.report.ReportEngine#paraValorDeTemplate`: conversão automática
      de qualquer campo `Enum` pra `.name()` String, reaproveitável por todo
      relatório futuro com campo enum (`BalanceteItemResponse.tipo`/
      `natureza`, `RazaoItemResponse.tipoPartida`). Frontend deste módulo
      fechado em 2026-10-11/12 — ver nota consolidada abaixo. **`gestao-compras-
      service` feito no backend em 2026-10-10** (pedidos de compra por
      período, filtro opcional de fornecedor/situação, validado ao vivo e
      conferido visualmente — sem bug encontrado, mesmo padrão já maduro).
      Frontend deste módulo também fechado em 2026-10-11/12. O usuário autorizou
      seguir direto pro próximo módulo sem pausa pra revisão de layout desta
      vez ("manda ver", 2026-10-10) — a pausa de 2026-09-27 fica registrada
      como prática padrão, mas não é mais bloqueante por padrão: seguir
      construindo e perguntar se a pausa deve voltar a valer.
      **`business-intelligence-service` feito no backend em 2026-10-10**
      (export dos 3 indicadores já existentes — Valor de Estoque/Curva ABC/
      Compras por Fornecedor —, validado ao vivo e conferido visualmente, com
      o fallback `#id` pra produto/depósito/fornecedor órfão herdado de graça
      do próprio DTO, que já denormaliza nome — único módulo do monorepo que
      já fazia isso antes desta rodada). Frontend deste módulo também fechado
      em 2026-10-11/12. **`controle-estoque-service` fechado por completo em
      2026-10-11** (saldo de estoque por depósito + ficha de movimentação por
      produto — os 2 relatórios que faltavam além da Curva ABC/piloto —,
      validado ao vivo e conferido visualmente, incl. um segundo achado
      técnico generalizado em `ReportEngine` pra campos `java.time.Instant`,
      mesma técnica já usada pra `Enum`). Frontend deste módulo também fechado
      em 2026-10-11/12. **`cadastro-base-service` fechado em 2026-10-11**
      (listagem cadastral de clientes/fornecedores/produtos, o relatório mais
      simples do lote — validado ao vivo e conferido visualmente; achado real
      corrigido ANTES de validar com volume: a 1ª versão pulava a hidratação
      das coleções de `Pessoa`/`Produto` no pressuposto errado de que isso
      evitaria N+1 — na real o mapper MapStruct monta essas coleções de
      qualquer forma, hidratar ou não, então pular a hidratação CAUSA o N+1
      em vez de evitar; corrigido reaproveitando as mesmas hidratações já
      usadas pelo `GET` paginado de cada recurso). Com isso, os 6 módulos
      originalmente escopados (financeiro/contabilidade/compras/BI/estoque/
      cadastro-base) estão todos fechados.
      **Os 5 módulos restantes (desenho em aberto) fechados em 2026-10-11**:
      `gestao-documentos-service` (documentos por pasta/tipo), `os-service`
      (ordens de serviço por período — achado real: `OsAbertura` tem 3
      coleções irmãs, mesmo padrão "hidratar por lado" já usado em
      `OsAberturaService`), `crm-service` (funil de oportunidades — relatório
      plano, diferente da visão Kanban já existente, que tem
      `List<OportunidadeResponse>` aninhada; situação default `ABERTA`),
      `fiscal-service` (notas emitidas por período — **o mais arquiteturalmente
      distinto do lote**: unifica NF-e/NFC-e/NFS-e/CT-e, 4 tipos sem shape
      comum, numa grade só via `SELECT new` com constructor expression JPQL
      por repositório, validado ao vivo com um documento real de cada tipo
      flipado via SQL pra `AUTORIZADA` — funcionou de primeira, nenhum bug),
      `loja-virtual-service` (pedidos por período — achado real: `PedidoResponse`
      não expunha `dataCriacao`, diferente de quase todo outro DTO do
      monorepo, corrigido adicionando o campo ao record). Todos os 5
      validados ao vivo com dado real, PDFs conferidos visualmente, RBAC
      positivo/negativo confirmado. **Com isso, os 11 módulos de negócio do
      monorepo têm export PDF/Excel no backend — escopo original da Fase 17
      fechado por completo.** **Frontend dos 15 relatórios restantes fechado
      em 2026-10-11/12** (a pedido do usuário, "Não deixe lacunas, implemente
      tudo"): botões reaproveitando filtro já existente da tela em
      Clientes/Fornecedores/Produtos (cadastro)/Saldos (estoque)/Documentos
      (GED, ganhou 3 selects novos só pro relatório)/Oportunidades (CRM, ganhou
      1 select novo); páginas novas sem view equivalente — Ficha de
      Movimentação (estoque), Pedidos de Compra por Período (compras), OS por
      Período, Notas por Período (fiscal, unifica NF-e/NFC-e/NFS-e/CT-e numa
      grade só); os 3 indicadores do BI e Pedidos da Loja Virtual também
      ganharam os botões. **Requisito confirmado pelo usuário (2026-09-27):
      todo relatório precisa ganhar integração com o frontend
      (`cactus-erp-web`), não só a API** — atendido por completo, nenhum dos
      23 relatórios do monorepo (8 originais + 15 desta rodada) ficou sem
      botão de exportar na tela. Validado sem navegador (indisponível nesta
      sessão) via contrato de API real contra o backend local — ver
      `cactus-erp-web/CLAUDE.md`, Entrega 22.
  Fechado em 2026-12-28: rollout e telas completos; Balancete deixou de imprimir "Empresa: #id"
  (o cabeçalho já traz a empresa da sessão).
- [x] **PDF/Excel dos relatórios mostram `#id` em vez de nome** (fiscal fechado em 2026-12-14) (vendedor,
      cliente, produto, fornecedor). A tela resolve os nomes via lookup
      cross-serviço; o arquivo exportado não, porque cada serviço só guarda a
      referência solta. Pra um relatório impresso/arquivado isso é uma
      limitação real. Decidir a abordagem antes do próximo módulo de
      relatórios: (a) o serviço que gera o relatório busca os nomes em lote no
      dono do dado (ex: `cadastro-base-service`) na hora de gerar; ou (b) nome
      denormalizado no momento da gravação (como o BI já faz). (2026-10-01)
      **Parcial em 2026-12-12 (abordagem a)**: `common.report.NomeResolver` + endpoints `GET /api/v1/{produtos,clientes,colaboradores,fornecedores}/nomes?ids=` (máx. 500) no cadastro-base; vendas, estoque e compras já exportam nomes (fallback `#id`). Sem teste de fluxo ponta a ponta com token. **Fechado em 2026-12-13**: financeiro (`pessoaNome` cliente/fornecedor no PDF/XLSX de títulos em aberto + `Empresa:` do cabeçalho de títulos e fluxo de caixa, via `RelatorioFinanceiroNomesService`/`CadastroNomesClientConfig`), OS e CRM (nome do cliente; OS também `Empresa:` e `Status:` no cabeçalho), vendas (`Vendedor:`/`Cliente:` do cabeçalho), estoque (`Depósito:`, lookup local), BI (`Empresa:`/depósito via cadastro-base e `GET /api/v1/depositos/nomes` do estoque), loja virtual (`Loja:`, lookup local). Novos endpoints: `GET /api/v1/empresas/nomes` (cadastro-base, `CADASTRO_EMPRESA_CONSULTAR`) e `GET /api/v1/depositos/nomes` (estoque, `ESTOQUE_CONSULTAR`); `seguranca-service` ganhou `CADASTRO_{CLIENTE,FORNECEDOR,EMPRESA}_CONSULTAR` pro client `financeiro-service`, `CADASTRO_EMPRESA_CONSULTAR` pra `os-service` e `business-intelligence-service` (autoridades calculadas na emissão do token; precisa reiniciar o seguranca-service). Fallback `#id` coberto por testes unitários em cada serviço. **Validado ao vivo com token em 2026-12-13** (relatórios de OS e títulos em aberto sem `#id` além do identificador do título/venda, `/empresas/nomes`, `/depositos/nomes`). GED fechado em 2026-12-13: cabeçalho `Pasta:`/`Tipo:` do relatório de documentos resolve o nome via repositório local (`RelatorioDocumentoNomesService`, fallback `#id`, teste unitário); colunas da tabela já traziam nomes. Testes dos `/nomes` feitos (2026-12-13, unitários sobre o controller com repositórios mockados: resolução, ids inexistentes, lista vazia, limite de 500 e authority de cada endpoint — `NomeLookupControllerTest` 4 casos, `DepositoControllerNomesTest` 3 casos; sem MockMvc/HTTP, o filtro de segurança em si não é exercitado por eles).

- [x] **BUG REAL corrigido (2026-12-13): saídas simultâneas de estoque vendiam a mais.** O teste de integração
      `MovimentoEstoqueIntegrationTest` (Testcontainers, 4 casos: custo médio ponderado 10@5 + 10@7 = 6, saída
      maior que o saldo → 422 sem alterar, 8 saídas simultâneas de 3 sobre saldo 10, 403) mostrou que
      `EstoqueMovimentoService.registrar` lia o saldo sem lock (read-modify-write): 8 de 8 saídas passaram na
      checagem de saldo insuficiente. Corrigido com `SaldoEstoqueRepository.buscarParaAtualizar` (`SELECT ... FOR
      UPDATE`); agora 3 aceitas e 5 com 422, saldo final 1. As **primeiras** entradas simultâneas do mesmo
      produto/depósito (saldo ainda inexistente) davam 500 por deadlock do InnoDB (FOR UPDATE sem linha trava só
      o intervalo) ou 409 por UNIQUE: o controller agora repete até 5 vezes em nova transação (padrão do
      financeiro) e o 5º teste (8 primeiras entradas de 2 → todas 201, saldo 16) passa. Saldos por lote ficam
      cobertos porque o lock do saldo pai é mantido até o fim da transação.

- [x] **Baixa de conta a receber sob concorrência verificada (2026-12-13)**: `BaixaContaReceberIntegrationTest`
      (Testcontainers) — 6 baixas simultâneas do valor total de um título de R$100: exatamente 1 aceita e 1
      linha gravada, estável em 3 execuções seguidas. Sem lock explícito no título (a proteção vem do lock
      pessimista da conta bancária no ledger de caixa); baixas parciais simultâneas (6 × R$40 sobre R$100) também
      nunca somam mais que o título. Conta a pagar coberta por `BaixaContaPagarIntegrationTest`.

- [x] **`seguranca-service` ganhou o primeiro teste automatizado (2026-12-13)**: `UsuarioIntegrationTest`
      (Testcontainers; sobe o servidor de autorização inteiro com as migrations V1+ e `ddl-auto=validate`) —
      senha gravada só como hash BCrypt (e nunca devolvida na resposta), login duplicado → 409, senha curta
      → 400, sem `SEGURANCA_GERENCIAR` → 403.       Pouco cobertos (1 teste): cadastro-base (254 classes), compras, CRM, GED, OS, loja virtual.

- [x] **`sincronizacao-service` ganhou testes e uma correção (2026-12-13)**: `PushLoteIntegrationTest`
      (Testcontainers, 4 casos): reenvio do mesmo `idOrigem` não duplica; payload sem campos obrigatórios →
      REJEITADO sem consumir a chave (reenvio corrigido é aceito); client de uma loja não empurra dado de
      outra (403); 8 entregas simultâneas do mesmo lote. Esta última pegou um problema real: 7 de 8 recebiam
      **409** (o UNIQUE da chave de idempotência barrava a corrida e o erro subia). Sem duplicar nada, mas um
      PDV que reenvia na hora via falha; o controller agora repete uma vez em nova transação e responde 201
      idempotente. `OutboxRelayServiceTest` (5 casos unitários: roteamento por tipo, campos extras de venda/caixa, broker fora do ar mantém RECEBIDO, payload corrompido não trava os demais). Falta testar o pull e os tipos venda/caixa/fiado de ponta a ponta no push.

- [x] **Recebimento de compra sob concorrência verificado (2026-12-13)**: `RecebimentoCompraIntegrationTest`
      (Testcontainers; estoque/financeiro/contabilidade mockados) — 6 recebimentos simultâneos de 4 sobre um
      item de 10: o total recebido nunca passa de 10 e no máximo 2 são aceitos, estável em 3 execuções. Achado
      residual **corrigido na sequência**: sem lock explícito, a proteção vinha só do deadlock do InnoDB
      (perdedoras com 500). `RecebimentoCompraService.registrar` agora trava o pedido com `FOR UPDATE`
      (`PedidoCompraRepository.buscarParaAtualizar`); o teste passou a exigir exatamente 2 aceitos e que as
      demais recebam 409/422 (nunca 500).

- [x] **BUG REAL corrigido (2026-12-13): confirmar a mesma venda em paralelo baixava estoque e gerava contas a
      receber em dobro.** `ConfirmarVendaIntegrationTest` (Testcontainers; estoque/financeiro/contabilidade
      mockados): 5 confirmações simultâneas → **5 aceitas** (a checagem `situacao == RASCUNHO` lia o mesmo
      valor em todas e a saga rodava 5 vezes). `VendaService.confirmar/cancelar` agora usam
      `VendaCabecalhoRepository.buscarParaAtualizar` (`FOR UPDATE`): 1 aceita, as demais 409/422, saída de
      estoque chamada uma única vez. **Gerar venda de um orçamento em paralelo** tinha o mesmo defeito (5 chamadas → 500 por deadlock/UNIQUE) e foi
      corrigido igual (`FOR UPDATE` no orçamento; teste exige 1 só venda). **Mesmo padrão tratado depois (2026-12-13)**: pedido de compra
      (adicionar/remover item, enviar, aprovar, cancelar → `FOR UPDATE`), aprovar orçamento da OS, baixa de kit (ordem fixa
      de travamento), NF-e (índice único em coluna gerada + retry), NFS-e/CT-e (retry sobre o UNIQUE existente),
      inventário e transferência. Teste de concorrência de pedido de compra: cancelar ×5 e cancelar×receber (3 rodadas), passam, mas não foram provados contra o código antigo (corrida probabilística). Teste de OS (aprovar orçamento ×6: 1 aceita; sem o lock passavam 6, provado): feito. Teste de kits concorrentes com componentes em ordem inversa (8 baixas, sem deadlock): passa, mas passava também sem a ordenação (deadlock não reproduzido; ordenação é preventiva). Sem teste dedicado:
      NFS-e/CT-e. `encerrar` OS e `trocarStatus` deixados sem lock de propósito (só gravam valor, repetição inofensiva).

- [x] **BUG REAL corrigido (2026-12-13): enviar/receber a mesma transferência de estoque em paralelo movimentava
      o estoque várias vezes.** 5 envios simultâneos → 5 aceitos (cada um lia `SOLICITADA`; o lock do saldo não
      bastou porque `enviar` já carregava o `SaldoEstoque` na sessão antes de travar, e o Hibernate devolve a
      entidade em cache, desatualizada, mesmo com `FOR UPDATE`). `TransferenciaEstoqueService` agora trava a
      própria transferência primeiro (`buscarParaAtualizar`) em enviar/receber/cancelar; teste novo em
      `MovimentoEstoqueIntegrationTest` (1 envio, 1 recebimento, destino com exatamente 10). **Alerta**: qualquer
      outro fluxo que carregue o saldo na sessão antes de chamar `registrar` (baixa de kit, finalizar inventário)
      pode ter a mesma defasagem — não verificado.

- [x] **BUG REAL corrigido (2026-12-13): finalizar o mesmo inventário em paralelo ajustava o estoque em dobro.**
      3 de 5 finalizações aceitas (cada uma lia `EM_CONTAGEM` e gerava os ajustes). `InventarioFisicoService`
      agora trava o inventário em iniciar/finalizar/cancelar (`buscarParaAtualizar`); teste: 1 aceita, saldo
      do item contado a menos cai exatamente 3. Estoque: 7 testes de integração (ledger, transferência,
      inventário). Resta verificar baixa de kit.

- [x] **BUG REAL corrigido (2026-12-13): renegociar o mesmo título em paralelo gerava parcelas em dobro.** 5
      renegociações simultâneas de um título de R$100 → 5 aceitas (10 parcelas novas = R$500 a receber). Contas a
      receber e a pagar agora travam o título (`buscarParaAtualizar`, `FOR UPDATE`) em baixa, estorno,
      cancelamento e renegociação; teste: 1 renegociação aceita, 2 parcelas. A conta a pagar recebeu o mesmo
      lock mas **não tem teste próprio** (só a conta a receber foi exercitada).

- [x] **`fiscal-service.gerarDeVenda` concorrente gerava duas NF-e (corrigido 2026-12-13).** V13 adiciona a coluna
      gerada `venda_ativa_id` (NULL quando CANCELADA/REJEITADA) com índice único `uk_nota_fiscal_venda_ativa`; o
      controller repete uma vez em `DataIntegrityViolationException` e a checagem `existsBy...` devolve o 409.
      `NotaFiscalUnicaPorVendaIntegrationTest` (MySQL real) prova o índice no banco; a corrida HTTP completa não
      foi testada (exigiria mockar `VendaClient`/`CadastroClient`). CT-e e NFS-e (`de-os`) já tinham UNIQUE no banco e
      ganharam o mesmo retry no controller (compila; sem teste HTTP).

## OS — ações simultâneas (feito em 2026-12-14)
- [x] Itens lançados ao mesmo tempo se perdiam no total da OS e o encerramento podia repetir; a OS agora é travada em toda alteração.
- [x] Padrão adotado: OS encerrada não aceita incluir/remover item ou equipamento (409 `OS_ENCERRADA`); status e evolução seguem livres.
- [x] Reabertura de OS encerrada: botão "Reabrir" (`OS_GERENCIAR`), motivo obrigatório registrado na evolução. NFS-e já emitida não muda.

## Ações simultâneas em CRM, GED e financeiro (feito em 2026-12-14)
- [x] Financeiro: resgate de aplicação, compensação/desconto de cheque e baixa de cartão podiam lançar o dinheiro em dobro; registros agora travados.
- [x] Compras: uma cotação gerava vários pedidos (até em sequência, e mesmo cancelada); agora só cotação aberta gera, uma vez. Requisição cancelada não gera pedido.
- [x] Fiscal: dois cliques em emitir/cancelar/encerrar transmitiam o mesmo documento duas vezes à SEFAZ (NF-e, NFC-e, NFS-e, CT-e, MDF-e travados).
- [x] Contabilidade: estorno simultâneo gerava dois lançamentos inversos.
- [x] Venda do PDV cancelada depois do repasse do cartão: decidido **não** lançar saída automática (o dinheiro segue no banco até a adquirente debitar; o ajuste entra pela conciliação). A tela de recebíveis agora marca "A devolver à adquirente".
- [x] CRM: lead podia ser convertido duas vezes (cliente sobrescrito) e oportunidade fechada como ganha e perdida; registros agora travados.
- [x] Duas versões enviadas ao mesmo tempo disputavam o mesmo número (uma falhava e deixava arquivo órfão); o documento agora é travado.
- [x] Documento excluído não aceita nova versão (409).

## Tarefas agendadas e réplicas (feito em 2026-12-14)
- [x] `@TarefaUnica` (common, `GET_LOCK` do MySQL): expiração de carrinho/pedido, lembrete, envio de e-mail, sincronização ERP da loja, relay da outbox e ETL do BI rodam em uma réplica por vez.
- [x] Corrigido: o envio agendado de e-mails da loja e o ETL agendado do BI rodavam sem transação (chamada interna do bean); os e-mails não ficavam marcados como enviados e seriam reenviados a cada 30 s.

## Loja — devolução parcial (feito em 2026-12-14, migration V22)
- [x] O comprador escolhe quantidades; reembolso com o cupom rateado, estoque (loja e ERP) só do que voltou e título do financeiro reduzido (`/de-pedido-loja/{id}/ajustar-valor`).
- Padrões adotados: frete não volta em devolução parcial; o pedido continua na situação em que estava; uma devolução por pedido; o faturamento e o ranking de produtos mais vendidos do painel descontam o que voltou.
- [ ] telas ainda não vistas em navegador; troca e NF-e de devolução seguem pendentes.

## Valores em reais no padrão brasileiro — feito (2026-12-14)

- Web: `shared/format/moeda.ts` (`moeda`, `duasCasas`) usado nas telas que mostravam `R$ 40.00`; relatórios PDF/Excel com `REPORT_LOCALE` pt-BR; total no e-mail do pedido com vírgula.
- Regra: valor exibido usa `moeda()`, nunca `toFixed(2)`.
- [x] Mensagens de erro do backend com valores (fiado, pagamentos do PDV) no formato brasileiro (`common.text.Moeda`).

## Cadastro base: numeração fiscal e pessoa com vários papéis (feito em 2026-12-14)

- [x] Reservas simultâneas repetiam o número de NF-e/NFC-e/CT-e/MDF-e (contador agora travado).
- [x] Salvar a Configuração Fiscal apagava série/número de CT-e e MDF-e e podia voltar o contador (ausente = mantém; a tela só envia o número alterado e ganhou os campos de CT-e/MDF-e).
- [x] Quem já era cliente não podia ser fornecedor/colaborador/transportadora (CPF/CNPJ repetido): a pessoa é reaproveitada.
- [x] NFS-e: RPS em branco é reservado automaticamente na série da empresa; número manual repetido é recusado (409). Se duas gerações da mesma OS correrem juntas, a perdedora deixa um salto na numeração (aceitável para RPS).

## Operacional / ambiente

- [x] **(RESOLVIDO: cada serviço lê `CACTUS_<SERVICO>_DB_PASSWORD`, default `_local`; ver memória do projeto)** Variável de ambiente GLOBAL `DB_PASSWORD` derruba todo serviço do
      ERP no boot** (`Access denied`, erro 1045). Ela provavelmente veio da
      mudança do `cactus-pdv` pra `${DB_PASSWORD:changeme}`. Todo serviço do ERP
      lê `${DB_PASSWORD:<senha_local>}`, então a variável global sobrescreve a
      senha de cada `*_app`. Contorno atual: `env -u DB_PASSWORD mvn -pl
      <servico> spring-boot:run`. Decidir a correção definitiva: renomear a
      variável do PDV (ex: `PDV_DB_PASSWORD`) ou usar um nome por serviço no
      ERP. (2026-10-01)

- [ ] **Processos Java em background não sobrevivem a reinício de sessão do
      harness — e o Docker Desktop também pode cair junto** — `mvn
      spring-boot:run` de cada serviço precisa ser resubido manualmente no
      início de toda sessão nova, antes de qualquer teste ao vivo. Reconfirmado
      em 2026-09-04 (Fase 11→13): desta vez o **Docker Desktop em si** também
      tinha caído entre sessões (não só os processos Java), derrubando junto
      `cactus-mysql`/`cactus-rabbitmq` — checklist de religamento completo:
      (1) `Start-Process "Docker Desktop.exe"` + aguardar o daemon responder
      (`docker ps`), (2) `docker start cactus-mysql cactus-rabbitmq` +
      aguardar `mysqladmin ping`, (3) subir os serviços Java na ordem
      (seguranca-service primeiro, os demais em paralelo depois), cada um
      com `CACTUS_RABBITMQ_USER`/`PASSWORD` quando aplicável (`controle-estoque-service`).
      Dados sobrevivem ao ciclo (volumes Docker persistem via `docker start`,
      não `docker run`), só o processo cai. Não é bug de código, só lembrete
      operacional recorrente — mas agora mais completo que a versão anterior
      desta nota. (`cactus-erp-web/CLAUDE.md` item 8; reconfirmado 2026-09-04)
- [x] ~~**`mvn install` em `common` corrompe o classloading de qualquer
      serviço já rodando**~~ — **achado e corrigido em 2026-09-12**, durante a
      validação do piloto de Saga (ver root `CLAUDE.md`, seção "Padrão Saga
      orquestrada"): sobrescrever o `.jar` de `common` em disco enquanto um
      JVM já tem esse classpath aberto corrompe a resolução de classes ainda
      não carregadas por aquele processo (Windows) —
      `NoClassDefFoundError`/`ClassNotFoundException` só aparece no primeiro
      request que precisar de uma classe nova de `common`, então "o serviço
      não deu erro" não é prova de que ele está saudável depois de um
      `mvn install common` feito com ele já no ar. **Regra prática**: depois
      de `mvn install` em `common` (ou qualquer módulo do qual outros
      dependam), reiniciar TODO serviço já em execução, mesmo os que não
      erraram na hora — não só o que estava sendo testado. Confirmado
      corrigido de verdade (não só reiniciado por precaução): os 5 serviços
      da sessão foram reiniciados e revalidados com smoke test funcional real
      (login + 1 endpoint de cada serviço com dado real, não só
      `/v3/api-docs`) — todos 200.
- [x] **(documentado 2026-12-13: tabela de serviços/portas/dependências em `cactus-erp-web/CLAUDE.md`)** `vendas-service.confirmar` agora depende de `financeiro-service` (porta
      8093) estar de pé** — achado ao vivo na Entrega 15 (`cactus-erp-web`,
      2026-09-06): `POST /vendas/{id}/confirmar` chama
      `POST /contas-receber/gerar-de-venda` (integração fechada em
      2026-09-05, ver root `CLAUDE.md`) — sem `financeiro-service` rodando, a
      confirmação falha com 502 (`VENDAS_FALHA_INTEGRACAO_FINANCEIRO`), erro
      só visível no log do `vendas-service`, sem nada explícito na UI além do
      toast genérico "Falha ao confirmar venda." Registrar `financeiro-service`
      na lista de serviços mínimos pra qualquer teste ao vivo que envolva
      confirmar uma venda (não é mais só seguranca+cadastro-base+estoque+
      vendas — a lista de "serviços necessários" no `cactus-erp-web/CLAUDE.md`,
      seção "Como rodar localmente", precisa de uma revisão geral, não só
      deste item).

## Reforma Tributária — IBS/CBS (fase 1 feita em 2026-10-25, ver `CLAUDE.md` raiz)
- [x] **NFC-e do cactus-pdv com IBS/CBS (2026-12-23)**: CST/cClassTrib padrão do produto sincronizados (`ProdutoSincronizacaoResponse` + PDV V12 `PRODUTO.CST_IBS_CBS`/`CLASSIFICACAO_IBS_CBS`), grupo UB do item + W03 no `NfceDocumentoBuilder` (`IbsCbsNfce`), validado no XSD. Só CRT 3, só com dado, sem dado = aviso no log (nunca bloqueia); 2027+ com produto classificado = recusa (sem alíquota oficial). Kill-switch `cactus.pdv.fiscal.ibs-cbs.habilitado` (padrão true). Detalhe em `docs/claude/fiscal-tributario.md`.
- [x] **PDV IBS/CBS, CST 200 (2026-12-24)**: `percentualReducaoIbs/CbsPadrao` no produto do ERP (cadastro V17, com preenchimento dos já classificados) e no sync; PDV V13 (`PERC_REDUCAO_IBS/CBS`, zera o cursor de PRODUTO para reler) e `IbsCbsNfce` emite CST 200 com `gRed` (sem percentual = sem grupo e aviso). Recalcular a tributação do produto recusa (422) cClassTrib que não é aceito em NFC-e. `MontadorPayloadErp` não mudou: a retaguarda não consome CST/cClassTrib da venda do PDV hoje (rever junto do SPED IBS/CBS). Alíquotas inalteradas (2027+ recusa com produto classificado).
- [ ] PDV IBS/CBS, restante: CST com grupos próprios (510/515/550, mesma dúvida fiscal abaixo) e alíquotas 2027+ quando publicadas (constante em `IbsCbsNfce`).
- [x] **NFC-e da Loja Virtual no Regime Normal (CRT 3) + IBS/CBS (2026-12-23)**: `NfceIniBuilder` (que mora no `fiscal-service`, não no `loja-virtual-service`) agora emite ICMS CST 00/40/41/60, PIS/COFINS CST 01/02/04-09/49/99 e o Simples segue intacto. Tributação do item vem do cadastro do produto (`ProdutoFiscalDTO`: `cstIcmsPadrao`, alíquotas, `cstIbsCbsPadrao`/`classificacaoIbsCbsPadrao`) via `TributacaoNfceRegimeNormal`; `ItemPedido` ganhou `produtoErpIdSnapshot` (loja V42) e `NotaFiscalConsumidorItem` as colunas de CST/valores (fiscal V15). IBS/CBS calculado como a NF-e/PDV (base = vProd − PIS − COFINS − ICMS); sem classificação = aviso no log, nunca bloqueio; 2027+ sem alíquota oficial com produto classificado = recusa (422, antes de reservar número); recalculado na emissão com as alíquotas do ano. **Dúvida aberta**: o layout do INI do ACBr para IBS/CBS na NFC-e não está confirmado — seções `[IBSCBSnnn]`/`[IBSCBSTot]` e chaves (`CST`, `cClassTrib`, `vBC`, `pIBSUF`...) são palpite pelo padrão da NT e ficam atrás de `cactus.loja.fiscal.ibs-cbs-nfce-ini` (padrão `false`); conferir na doc do ACBr Monitor e validar em HML antes de ligar. Limites: ICMS CST 20/10/70/ST/diferimento recusados (`NFCE_ITEM_TRIBUTACAO_NAO_SUPORTADA`; cadastro não entrega redução de base por item); CST de PIS/COFINS não existe no cadastro — regra alíquota>0 → 01, senão 49; CST IBS/CBS com redução de alíquota/restrição = aviso e item sem grupo. **Não resolve** a decisão fiscal do E0 (venda online interestadual exige NF-e 55) — registrada, não decidida; nada foi emitido.
- [ ] Simples Nacional/MEI: aguardar a NT específica (**confirmado na v1.61 de 09/12/2026: ainda não publicada**; ver `docs/claude/fiscal-tributario.md`, "Conferência contra a NT oficial v1.61").
- [x] ~~**Auditar a NF-e IBS/CBS contra a NT 2025.002 v1.61**~~ — **feito em 2026-12-12**: schema PL_010i só acrescenta opcionais, fórmulas equivalentes, XML validado contra o XSD oficial no teste (36 testes verdes). Detalhe em `docs/claude/fiscal-tributario.md` ("Resultado da auditoria"). Pendências abertas abaixo (alíquotas 2027, `vProdLiq`).
- [x] **CST com grupos próprios (2026-12-23, NT v1.61 / PL_010i)**: diferimento 510/515 (`gDif` em IBS-UF/Mun/CBS + `vDif` nos totais W03), tributação regular (`gTribRegular`: todo CST 550 e as 200022/200024) e redução de alíquota CST 200 (inclui 100% e IBS ≠ CBS, ex. 200025) calculados, montados e validados no XSD oficial, com recusa 422 de CST × cClassTrib incoerente e de cClassTrib que a tabela não aceita em NF-e. **Atrás de flag desligada** `cactus.fiscal.ibs-cbs.cst-estendidos-habilitado` (+ `cactus.cadastro.ibs-cbs.cst-estendidos-habilitado` no cadastro-base) porque a NT não define: (a) o `pDif` por cClassTrib (`percentual-diferimento`, sem padrão) e (b) a classificação regular (`cClassTribReg`) por operação (`classificacao-regular`, sem padrão) — sem o parâmetro, 422 com o motivo. Detalhe em `docs/claude/fiscal-tributario.md` ("CST com grupos próprios na NF-e").
- [ ] **Dúvida fiscal para o contador/SEFAZ (bloqueia ligar a flag em produção)**: qual `pDif` vale para 510001/515001 (art. 138 LC 214?) e qual `cClassTribReg` informar em cada cClassTrib 550xxx/200022/200024 (hoje um valor global por configuração). Definido isso, guardar a classificação regular (e o pDif) por classificação/configuração tributária em vez de config global.
- [ ] CST **recusados de propósito** (sem fonte de dado ou regra "implementação futura" na NT): 620 (monofásica `gIBSCBSMono` — qBCMono, adRem por combustível), 800 (`gTransfCred`), 810 (`gCredPresIBSZFM`), 811 (`gAjusteCompet`), 820, 830, 220/221/222 (a tabela oficial não os aceita em NF-e) e, sem emitir, crédito presumido `gCredPresOper` (a tabela só *permite*; precisa de cCredPres/vBCCredPres do documento do fornecedor), `gDevTrib`, `gTribCompraGov`, `gEstornoCred`, `gRedBC`.
- [ ] Imposto Seletivo (grupo IS) e `vNFTot`/`vItem` (regras ainda "implementação futura" na NT).
- [ ] Alíquotas de 2027+: inserir em `aliquota_ibs_cbs_vigencia` por migration quando definidas em lei (hoje 2027 → 422 de propósito).
      **Atualização 2026-12-12 (NT v1.61)**: IBS-UF 0,05% e IBS-município 0,05% em 2027/2028 estão na NT (UB18-10/UB37-10); **falta a CBS de 2027** — notícias dizem 10,5% (Senado, 09/12) mas a resolução publicada não foi confirmada. Quando sair no DOU: migration em `aliquota_ibs_cbs_vigencia` com as três alíquotas de 2027 e teste. Sem isso, NF-e de Regime Normal emitida a partir de 01/01/2027 leva 422.
- [ ] NT 2026.008: `vProdLiq`/`vUnComLiq` (valor líquido) e `vProd` incluindo IBS/CBS/IS a partir de 2027 — implantação em produção ainda "futura" (v1.02); acompanhar a data.
- [ ] Atualização da tabela oficial de cClassTrib: conferida em 2026-12-15 contra a página pública da SVRS (18 CST, 173 cClassTrib, última publicação 2026-10-30): idêntica à V13, nenhuma migration de delta necessária. Repetir quando houver nova publicação (`cadastro-base-service/ferramentas/gerar_catalogo_ibs_cbs.py`).
- [ ] SPED (EFD) com IBS/CBS.
- [ ] Emissão contra ACBr/SEFAZ reais (mesmo bloqueio de certificado de toda a emissão).

- [x] **`cactus-loja-web` instalado, compilado e validado ao vivo (2026-12-14, Next 16.5.1, 0 vulnerabilidades).** Carrinho/checkout/acompanhamento entregues em 2026-12-14 (ver abaixo). Falta imagens de produto, tema por loja e multi-loja por domínio. Histórico: escrito mas NUNCA instalado/compilado (2026-12-13). Arquivos criados à
      mão em `cactus-loja-web/` (home, detalhe de produto, cliente da API pública da vitrine). `create-next-app` e
      `npm install` foram negados pelo classificador do harness; depois de liberar a regra de Bash (ou rodar na mão):
      `npm install && npm run typecheck && npm run build`, corrigir o que quebrar e validar ao vivo. Depois: carrinho,
      checkout, multi-loja por domínio.

- [ ] **E1 (e-commerce) — só falta validar o Mercado Pago no sandbox (credenciais) e o cartão (2026-12-31).** Feito:
      adaptador MP (PIX, boleto básico, webhook, reembolso; só testado com mock, agora envia o vencimento do PIX/boleto),
      reembolso total/parcial idempotente, expiração de PIX/boleto, pedido sem pagamento devolve a reserva (e espera o
      boleto/PIX vencer antes de cancelar), e card "Pagamentos" no detalhe do pedido (reembolsar e decidir antifraude).
      Falta: sandbox do MP, cartão no MP (ver `ecommerce-roadmap.md`), estorno feito no painel do MP não volta ao ERP.
      Tela do card não vista em navegador. Reiniciar loja-virtual-service.

- [ ] **E2 (e-commerce) — falta validar Melhor Envio no sandbox (credenciais) e etiqueta/rastreio automáticos (2026-12-13).** Cotação e
      cobrança de frete com provedor simulado funcionam e estão testadas (ver `docs/claude/ecommerce-roadmap.md`, seção 6).
      **Feito em 2026-12-23**: peso/dimensões por produto e variante com fallback variante→produto→padrão da loja→global (V41), cotação por itens
      (volumes/peso cubado, `AgrupadorVolumes`), repasse por volume ao Melhor Envio, retry com backoff + timeouts configuráveis, cupom `FRETE_GRATIS`
      (cotação simula com `cupom`; checkout consome 1 uso e zera o frete) e campos no ERP web (produto, variante, loja, cupom).
- [x] 2026-12-23 Frete por itens e cupom FRETE_GRATIS (84e928c, b0d0795). E2 segue aberto (Melhor Envio no sandbox, etiqueta/rastreio automáticos).

- [x] 2026-12-28 E3: as opções de e-mail de Configurações da loja eram gravadas e ignoradas; agora valem (remetente, responder para, assinatura, avisos ao comprador, lembrete de carrinho) e o lojista recebe "Novo pedido". Assunto/texto editáveis por evento: feito (V43, `configuracao/modelos-email`, card em Configurações da loja).
- [x] 2026-12-28 E3: envio SMTP configurável por `CACTUS_LOJA_EMAIL_*` (desligado sem host; certificado TLS conferido; retentativa 1m/5m/30m/2h, V57; compose e `.env.example`). Testado só com SMTP falso local; falta validar com provedor real (credenciais).
- [ ] **E3 (e-commerce) — falta validar SMTP com provedor real e WhatsApp (templates por loja feitos, V43).** Outbox e
      despachante prontos e testados com enviador simulado (ver `docs/claude/ecommerce-roadmap.md`, seção 6). Ruído conhecido
      de teste: o despachante agendado de contextos Spring em cache loga `Unexpected error occurred in scheduled task` quando o
      MySQL do Testcontainers já foi derrubado — não afeta os resultados.

- [x] 2026-12-14: cancelar venda CONFIRMADA (vendas-service): saga CANCELAR_VENDA devolve estoque, cancela contas (estrito: 409 se título com baixa/renegociado), comissões CANCELADO, estorno contábil. Estorno de recebível já recebido segue pendente (decisão do usuário).
- [ ] 2026-12-14 Mercado Pago (`MercadoPagoGatewayPagamento`) e Melhor Envio (`MelhorEnvioProvedorFrete`) implementados e mesclados, desligados por padrão (`cactus.loja.pagamento.mercado-pago.enabled`, `cactus.loja.frete.melhor-envio.enabled`), testados só com mock. Pendente: validar no sandbox com credenciais; MP: cartão (token do SDK JS), boleto (CPF/endereço), janela de tolerância do `ts` do webhook; ME: ~~dimensões por variante, cálculo por itens, retry~~ (feito 2026-12-23, só com mock). Web: rodar `npm run gen:api loja-virtual` (paths de /cupons faltam no .d.ts editado à mão) e validar telas de cupons no navegador. Navegador (2026-12-31): cupons: criar e inativar OK.
- [x] 2026-12-14 **Carrinho, checkout, pagamento e acompanhamento na vitrine** (`cactus-loja-web`), validados ao vivo. Dados preservados após erro (resolvido no mesmo dia). Pendências: conta do comprador (hoje só o último pedido do navegador); validar em celular real.
- [x] 2026-12-14 Carrinho abandonado (E3): `PUT /api/v1/carrinhos/{token}/contato` + `LembreteCarrinhoService` (1 aviso por carrinho, janela 48h, outbox existente; V11). Pendente: storefront chamar /contato no checkout; SMTP real (hoje LogEnviadorEmail).
- [x] 2026-12-14 Rastreio (E2): `marcar-enviado` aceita `{transportadora, codigoRastreio}` (corpo opcional), vai no e-mail de envio; `GET /api/v1/carrinhos/{token}/acompanhamento` público sem dados pessoais (V12). Pendente: storefront (página de acompanhamento) e etiqueta/rastreio automático via Melhor Envio; regenerar contratos web (`gen:api`) para PedidoResponse.codigoRastreio.
- [x] 2026-12-14 E5 lojista self-service, parte 1 (loja-virtual-service): `EscopoLoja` — token com claim `lojaId` só lê/altera a própria loja (pedidos, cupons, categorias, atributos, produtos, variantes, relatório; criar/cancelar assinatura de loja só staff); sem claim = staff. Coberto por `IsolamentoLojaIntegrationTest` (sem prova negativa contra o código sem guard). **Falta (seguranca-service)**: vincular usuário→loja (`usuario.loja_id`), emitir o claim `lojaId` no JWT de usuário (hoje só em client_credentials), papel "Lojista" com LOJA_CONSULTAR/LOJA_GERENCIAR, tela de convite/cadastro do lojista; e painel web com login por loja. Até lá nenhum token de usuário carrega o claim, então o comportamento atual não muda.
- [x] 2026-12-14 E5 parte 2 (seguranca-service): `usuario.loja_id` (V18, definido só na criação via `POST /api/v1/usuarios` com `lojaId`); token do lojista leva o claim `lojaId` e SOMENTE `LOJA_CONSULTAR`/`LOJA_GERENCIAR` (papéis atribuídos são ignorados), nos 3 emissores; lojista não troca empresa emissora, subdomínio nem plano da loja. Testado em `UsuarioIntegrationTest` (claims) e `IsolamentoLojaIntegrationTest`. **Falta**: validar ponta a ponta com login real (auth code/dev-login) contra a loja; tela web de cadastro do lojista e menu reduzido; o `lojaId` informado não é validado contra o loja-virtual-service; restrição de campos do lojista em `atualizar` agora tem teste (`lojistaEditaDadosDaLojaMasNaoEmpresaSubdominioNemPlano`, 2026-12-15).
- [x] 2026-12-14 E5 web: cadastro de usuário "Lojista da loja", menu/início reduzidos (redireciona a pedidos, sem seletor de empresa), lojista sem "Nova Loja"/assinatura/subdomínio/empresa/plano. **Não visto em navegador**; o `.d.ts` de segurança foi editado à mão (regenerado em 2026-12-14); edição de usuário lojista (PUT sem lojaId) preserva o vínculo no backend. Navegador (2026-12-31): criação do lojista, menu reduzido, redirecionamento a pedidos e troca de senha OK.
- [x] 2026-12-14 E5 ponta a ponta validado local (serviços reais + MySQL local): lojista entra, só vê a própria loja, 403 nas alheias e no ERP, campos de plataforma preservados. Achado e corrigido: `dev-login`/`trocar-empresa` gravavam claim `empresaId` nulo (500 para usuário sem empresa). Falta só ver as telas web no navegador (fluxo auth code).
- [x] 2026-12-14 Contratos web de `seguranca` e `loja-virtual` regenerados a partir dos serviços reais (cupons, rastreio, acompanhamento, contato); timeout do `gen:api` de 2s para 15s. `tsc`, lint e 37 testes ok.
- [x] 2026-12-14 **Imagens de produto** (upload no ERP web, API pública, vitrine) e rastreio informado no envio pelo painel. Pendente: ver as telas do ERP web em navegador; em produção apontar `CACTUS_LOJA_IMAGENS_PATH` para volume persistente com backup; redimensionar imagens (hoje vai o original). Navegador (2026-12-31): tela do produto com as imagens vista; upload não refeito.
- [x] 2026-12-14 **Multi-loja por subdomínio e SEO** na vitrine (`LOJA_DOMINIO_BASE`, título/canonical/Open Graph, sitemap, robots), validado ao vivo por header Host. Pendente: DNS curinga + TLS no deploy; domínio próprio por lojista.
- [x] 2026-12-14 **Cor da marca por loja** (white label: `loja.cor_primaria`, campo no ERP web, texto claro/escuro automático). Pendente: logo, banner.
- [x] 2026-12-14 **Imagens reduzidas a 1600px, rotação EXIF aplicada e metadados/GPS removidos** (WebP passa sem tratamento) e **logo da loja** (painel + cabeçalho da vitrine).
- [x] 2026-12-14 **Conta do comprador** por link de e-mail (`/entrar`, `/meus-pedidos`). Depende de SMTP real; definir `CACTUS_LOJA_VITRINE_URL` no deploy. Limite por IP fica no proxy reverso do deploy (a API só enxerga o servidor do site); na aplicação há o limite de 3 links ativos por comprador.
- [x] 2026-12-14 E7: comprador pede a devolução em "Meus pedidos" (enviado, ou entregue há até `cactus.loja.devolucao.prazo-dias`=7); loja aprova/recusa/conclui em Loja Virtual > Devoluções; concluir reembolsa pelo gateway e repõe estoque (opcional); pedido vira DEVOLVIDO. Migration V17. Testes de integração e fluxo do comprador ao vivo OK; tela do lojista **não vista em navegador**. Cupom usado não é devolvido; devolução recusada não pode ser reaberta. Navegador (2026-12-31): tela do lojista abre (quadro vazio); aprovar/recusar/concluir sem pedido em devolução.
- [x] 2026-12-14 E6 fatia 1 (modo canal): depósito do ERP por loja e produto do ERP por variante (só plataforma); preço/saldo vêm do ERP (cron 5 min e botão); venda paga lança SAIDA e cancelamento/devolução lança ENTRADA (outbox `integracao_estoque`, idempotente no ERP por `VENDA_ONLINE`+item). Telas em Lojas > ERP e na variante.
- [x] 2026-12-29 E6: pedido pago vira Venda CONFIRMADA no vendas-service (sem estoque, título, comissão ou NF-e; contábil VENDA_FATURADA; cancelamento/devolução total cancela). Ligar em Loja > ERP (vendedor, condição, tipo de nota, forma; exige depósito e cliente). Vínculo em lote GTIN/SKU agora com prévia. Devolução parcial reduz itens, total e comissão pendente da venda (contábil: estorno parcial proporcional datado de hoje, `POST /api/v1/contabilizacao/eventos/ajuste`, V6 do contabilidade; não há fechamento contábil no sistema, e o original não é alterado). Limites: NF-e emitida à mão sobre ela não é impedida; tela não vista em navegador. Cópia do comprador para o CRM: depende de decisão LGPD. Navegador (2026-12-31): modal ERP da loja visto.
- [x] 2026-12-14 Modo canal exercitado com segurança + cadastro + estoque + loja reais (11 checagens OK). Falta ver as telas em navegador.
- [x] 2026-12-14 E6 fatia 2: venda online paga gera conta a receber (origem PEDIDO_LOJA, cliente definido por loja; PIX D+1, boleto D+2, cartão D+30); cancelamento/devolução cancela o título (título com baixa fica como pendência para acerto manual). A baixa do título continua manual/conciliação.
- [x] 2026-12-14 E8 avaliações: só de pedido ENTREGUE, uma por comprador e produto, publicação imediata; loja oculta/responde em Loja Virtual > Avaliações; vitrine mostra média e lista (só o primeiro nome). Tela do lojista não vista em navegador. Navegador (2026-12-31): tela do lojista abre (vazia).
- [x] 2026-12-28 E8 fechado: carrinho abandonado com consentimento registrado (LGPD), 1 lembrete/dia e 3/semana por e-mail, nada se já comprou, descadastro e recuperação do carrinho pelo link (V56; `/carrinho/recuperar` e `/descadastrar` na loja; situação do lembrete no painel). Avaliações já atendiam (só pedido entregue; loja oculta/responde). Pendente: SMTP real; publicar só após aprovação (hoje a moderação é posterior).

## Telas conferidas no navegador (2026-12-31)
- [x] Produção, estoque (central, qualidade, consumo interno, desmontagem), loja (listas, cupons), lojista e sino. Corrigidos: apontamento de produção sempre dava 500 (cliente lia `content`/`totalPages` em vez de `conteudo`/`totalPaginas`; **reempacotar e reiniciar o producao-service**); plano de inspeção dava 400; mensagens de erro do servidor não apareciam em 8 telas de estoque/compras; listas da loja mostravam "vazio" quando o servidor exigia escolher a loja; consultas com loja/empresa vazia (400/403) no modal ERP e no de cupom.
- [ ] producao, agentes e mobile-bff não sobem no MySQL local (usuários `*_app` inexistentes; precisa de root para o provisionamento). A validação usou H2 em memória.
- [ ] Menor: `GET /ordens/{id}/disponibilidade` é refeito logo após liberar/cancelar e devolve 422 (sem efeito visível).

## Telas conferidas no navegador (2026-12-14)
- [x] Empresa > Configuração Fiscal, Recebíveis de cartão, NFS-e e as telas da Loja Virtual (lojas, pedidos, devoluções, avaliações, desempenho, cupons, produtos) abrem sem erro de API, na maioria com a lista vazia (ações com dados ainda não exercitadas na tela). Corrigido o aviso de formulário preenchido antes de existir nas abas de configuração da empresa.
- [x] 2026-12-14 Tela Início sem dados de exemplo: faturamento do mês (BI), a receber e a pagar vencidos, produtos acabando e clientes ativos, conforme a permissão; cada cartão abre a tela de origem. O seletor de empresa mostra o nome em vez do número.

## Instalação em servidor (2026-12-15)
- [x] `deploy/`: Docker Compose com os 14 serviços, MySQL, RabbitMQ, vitrine e proxy HTTPS, gerador de senhas/chave, backup e guia. Validado do zero nesta máquina (login por HTTPS, sem erro no navegador, backup gerado).
- [ ] Instalação: testar num servidor Linux real com domínio público (certificado automático) e agendar o backup. A restauração (`restaurar.sh`) foi testada localmente (dados alterados depois da cópia voltam ao que eram). A primeira subida leva uns 4 minutos (migrations em paralelo).
- [x] 2026-12-15 Login com trava temporária: 5 senhas erradas seguidas bloqueiam aquele login por 15 minutos (até a senha certa é recusada), por memória do `seguranca-service` (`cactus.security.login.max-tentativas` e `bloqueio-minutos`); validado ao vivo. Limite: com várias cópias do serviço cada uma conta sozinha, e não há limite por IP (fica no proxy).
- [x] 2026-12-15 LGPD do comprador na loja: baixar os próprios dados (`GET /vitrine/{sub}/meus-dados`, página `/meus-dados`) e excluir a conta (`DELETE .../minha-conta`: apaga nome, e-mail, telefone, CPF, avaliações, mensagens e acessos; pedidos ficam sem identificação; recusa com pedido ou devolução em andamento). Botões em Meus pedidos > Meus dados e privacidade (conferidos no fluxo e2e da vitrine real: seção aparece e o download devolve os dados do comprador; a exclusão em si só tem teste no backend). Falta: o endereço de entrega e o CPF na nota ficam nos pedidos e no `fiscal-service` pela obrigação fiscal; exclusão de cliente do ERP (CRM/cadastro) e consentimento de marketing ainda não existem.
- [x] 2026-12-15 LGPD do cliente no ERP: `POST /api/v1/clientes/{id}/anonimizar` (permissão CADASTRO_CLIENTE_EXCLUIR) apaga nome, contatos, endereços, telefones e documento pessoal e inativa o cliente; recusa (422) se a pessoa também for fornecedor, colaborador ou transportadora. Botão Anonimizar no formulário do cliente (visto em navegador: botão e confirmação aparecem; a anonimização em si não foi clicada). Notas fiscais já emitidas ficam como estão (obrigação fiscal). Falta: consentimento de marketing.
- [x] 2026-12-15 Loja: o formulário do carrinho avisa que o e-mail serve só para guardar o carrinho e mandar no máximo um lembrete (uma notificação por carrinho já era garantida por UNIQUE). Não existe lista de ofertas nem envio de marketing; se um dia existir, precisa de consentimento próprio e link de descadastro.
- [x] 2026-12-15 E9 limite de produtos por plano (padrão adotado, configurável): BASICO 200, INTERMEDIARIO 2000, PREMIUM sem limite (`cactus.loja.plano.limite-produtos.*`, 0 = sem limite); `POST /produtos-loja` acima do limite → 422 `LOJA_PLANO_LIMITE_PRODUTOS`. Valores são suposição minha: confirmar com o comercial. A importação do catálogo do ERP também respeita o limite (o excedente vai para "ignorados"). Falta: cobrança recorrente e onboarding.
- [x] 2026-12-15 E9 uso do plano: `GET /api/v1/lojas/{id}/uso-plano` (plano, limite, produtos; lojista só da própria loja) e linha "Plano X: N de M produtos" em Loja Virtual > Produtos (visto em navegador: "Plano BASICO: 1 de 200 produtos").
- [x] 2026-12-15 E9 onboarding do lojista: em Loja Virtual > Lojas > Nova Loja, login e senha inicial (mín. 8) opcionais criam já o acesso do lojista preso à loja nova; falha ao criar o usuário avisa e a loja fica. Validado em navegador (loja e usuário criados com `loja_id` certo; dados de teste apagados). Falta: e-mail de boas-vindas (depende de SMTP), troca obrigatória da senha inicial, cobrança recorrente.
- [x] 2026-12-15 Troca da própria senha: `POST /api/v1/auth/minha-senha` (senha atual obrigatória, nova ≥ 8 e diferente) e item "Alterar minha senha" no menu do usuário do ERP. Antes só o administrador trocava senha, então o lojista ficava preso à senha inicial. Validado em navegador (senha errada mantém o modal; certa grava o hash novo). 
- [x] 2026-12-15 Senha provisória: usuário criado pela API ou com senha redefinida por administrador ganha `usuario.senha_provisoria` (V19, `GET /auth/me` devolve `senhaProvisoria`); o ERP abre um modal que não fecha até ele trocar a senha (visto em navegador). Não bloqueia a API, só a tela; usuários antigos e o administrador inicial não são marcados. Falta: e-mail de boas-vindas/redefinição (depende de SMTP).
- [x] 2026-12-15 Backup: `deploy/backup.sh` agora apaga cópias com mais de `MANTER_DIAS` (padrão 14; só os arquivos `bancos-*`, `ged-*`, `loja-*`) e `deploy/agendar-backup.sh <pasta> [hora]` coloca a cópia diária no cron. A retenção foi testada isolada em pasta temporária; o agendamento (`crontab`) **não foi executado** (máquina de desenvolvimento é Windows), testar no servidor Linux.
- [x] 2026-12-15 Dependências do ERP web: `npm audit fix` corrigiu react-router e follow-redirects (produção agora com 0 vulnerabilidades; tsc, build e 52 testes ok). A vitrine já estava com 0. Sobram avisos só de ferramentas de desenvolvimento (vitest, source-map-js, undici), que não vão no pacote final; corrigir quando sair versão compatível sem quebrar os testes.
- [x] 2026-12-15 Em produção a senha do `admin` vinda de `CACTUS_ADMIN_SENHA_INICIAL` (que fica no `.env`) também é provisória: o primeiro acesso exige trocar (coberto em `ImplantacaoSeguraTest`). Em desenvolvimento não marca.
- [x] 2026-12-15 Push de alerta com o sistema fechado: coletor no `mobile-bff-service` e Web Push em código (2026-12-16); em 2026-12-28 o coletor passou a cobrir também os alertas graves do PDV (`sync-erro`, `sync-parada`, só da loja da empresa), com `SINCRONIZACAO_CONSULTAR` no client de serviço. Reiniciar seguranca-service e mobile-bff-service. Fora do coletor seguem os alertas não graves; falta servidor HTTPS + aparelho real.
- [x] 2026-12-15 CI no GitHub (`.github/workflows/ci.yml`): a cada push na main e em pull request roda os testes do backend (Java 25, Testcontainers), e no ERP web e na vitrine: tsc, lint, testes, build e `npm audit` de produção. Rodou no GitHub e está verde (runs de 2026-12-17/18).
- [x] 2026-12-18 Sincronização PDV → ERP, revisão do fluxo (lida no código, validada ao vivo): o PDV enfileira em `SINCRONIZACAO_ENVIO` (outbox), envia a cada 60 s em lotes de 100 por tipo, deduplicado por `idOrigem`; o ERP valida o envelope, grava `RECEBIDO`, o relay publica no RabbitMQ a cada 5 s e os consumidores aplicam (`PROCESSADO` ou, esgotadas as tentativas, `ERRO`). Lacunas: (1) o PDV marca `E` (enviado) quando o ERP aceita o envelope e **nunca descobre** que o consumidor falhou depois (vimos 145 baixas de estoque em `ERRO` com o PDV mostrando tudo enviado) — falta um retorno do status final para o painel do PDV; (2) baixa de estoque vinda do PDV é recusada com "saldo insuficiente" se o saldo do ERP for menor que o do caixa, mas a venda já aconteceu: decidir se o consumidor aceita saldo negativo para origem PDV e sinaliza a divergência em vez de recusar; (3) o envio é de 100 por tipo por minuto, sem repetir até esvaziar a fila (backlog grande demora); (4) `REJEITADO` (`R`) nunca é reenviado sozinho, mesmo depois de corrigido o cadastro no ERP. RESOLVIDO: ERP aceita saída do PDV com saldo negativo (marca DIVERGÊNCIA na observação), `GET /api/v1/sync/retorno` devolve o status final, PDV marca "Recusado pelo ERP" (migration V5), reenvio em rodadas de até 50 lotes e REJEITADO reaberto após 10 min (até 5 tentativas). VALIDADO ao vivo em 2026-12-18 (`ValidacaoSincronizacaoPdvIT`: todos os tipos chegam ao ERP sem erro).
- [x] 2026-12-18 PDV: padrão único das janelas flutuantes (`PopupPadrao`, ligado em `JavaFxApplication`): F1–F12/ESC dos rótulos dos botões funcionam com o foco em qualquer campo, ESC fecha (janela travada continua travada), ENTER aciona o botão em foco, foco inicial no primeiro campo, moldura única (cabeçalho + rodapé com as teclas) e Alert/Dialog com letra de atalho (S/N) e tema da marca. Testado com JavaFX de verdade (`PopupPadraoVisualTest`, `-Dpopup.visual=<pasta sem espaços>`): F2, ESC e N. **Falta ver as 30 telas reais abertas** (cada uma tem CSS próprio; só a moldura e os alertas foram padronizados) e revisar as que tratam as mesmas teclas com outro significado. ATUALIZADO: o visual verde da moldura foi descartado; as janelas seguem a identidade da tela de venda/pagamento (`popup-pdv.css`: cabeçalho azul, cartões, barra de ações) e o Alert usa `popup-padrao.css` azul. Migradas: CancelarItem, IniciarMovimento, PesquisaCliente. Conferidas abrindo as janelas reais (`TelasReaisIT`, schema e2e) e padronizadas: DescontoAcrescimo, Devolucao, OperacaoCaixa, SelecionarItem, RecuperarCupom. Pendente: RelatorioZ, MenuPrincipal; Login refeito (marca à esquerda, formulário à direita) e Consulta/ConsultaCupom/Conferência/SincronizacaoErp padronizadas; Quiosque e TelaBloqueio padronizados; logo do login animado (entra com pop, flutua e pulsa brilho). Nada pendente de padrão visual no PDV; as telas legadas Pdv3/pdv/pdv2 foram removidas em 2026-12-18.

- [x] 2026-12-18 (FEITO no mesmo dia: o bloco lista as vendas por forma de pagamento, `vendasPorForma` no `RelatorioZ`) PDV: o Relatório Z mostrava o bloco "VENDAS POR FORMA DE PAGAMENTO" ainda como placeholder ("—" e "aguardando item 7"); `RelatorioZController.carregar` não preenche o bloco. Ligar aos totais por forma de pagamento que o `FechamentoMovimentoService` já consolida (ou remover o bloco).

## PDV — validação de vendas, pagamentos e sincronização + logs (feito em 2026-12-18)
- Feito: `ValidacaoFluxoPdvIT` (venda, troco, todas as formas, fiado, cancelamentos, conferência/Relatório Z) e `ValidacaoSincronizacaoPdvIT` (pull de cadastro e 9 tipos PDV→ERP, todos PROCESSADO, 0 ERRO). Corrigidos: dinheiro/fiado identificados pelo tPag da NFC-e (ERP usa "01", PDV usava "001"); troco só em forma que aceita; configuração do ERP era descartada em banco novo.
- Logs: `logback-spring.xml` (`~/CactusPDV/logs`, `CACTUS_PDV_LOG_DIR`; `pdv.log` 30 dias, `pdv-erro.log` 90 dias; SQL/parâmetros desligados; máscara de CPF/CNPJ/senha/token/cartão), código de protocolo `PDV-AAAAMMDD-XXXXXX` na tela + tabela `PDV_INCIDENTE` (V6), e pacote de diagnóstico zip (F8 na tela de sincronização).
- Feito (G1, 2026-12-18): fechamento de caixa sincroniza como `FECHAMENTO_CAIXA` (PDV monta turno `STATUS_MOVIMENTO='F'`; ERP valida, roteia ao financeiro e grava em `fechamento_caixa_pdv`, V11, só auditoria — a divergência em dinheiro continua pela CONFERENCIA_CAIXA). Validado ao vivo em `ValidacaoSincronizacaoPdvIT`.
- Feito (G2, 2026-12-18): emitente fiscal (CNPJ, IE, razão social, fantasia, CRT, endereço, IBGE, UF, telefone) vem da Empresa do ERP em `GET /api/v1/sync/configuracao-loja` (campo `emitente`) e é gravado em `LOJA_CONFIGURACAO`; campo vazio no ERP não apaga o do terminal. Fica de fora de propósito: certificado A1 e senha (segredo, instalado por terminal via `cactus.pdv.fiscal.*`) e ambiente/série da NFC-e (decisão por terminal, evita virar produção sozinho). A Empresa demo do ERP não tem endereço/UF/IE preenchidos.
- Feito (G3, 2026-12-18): caixa sem `PDV_CONFIGURACAO` ganha a linha na importação e já recebe a política de desconto/acréscimo do ERP.
- Decisão (G4, 2026-12-18): forma de pagamento é cadastrada no ERP e vai para o PDV (pull); forma criada só no PDV (sem `ID_ERP`, ex.: fiado local) não sobe, de propósito — o ERP é o dono do cadastro.
- Feito (G5, 2026-12-18): incidentes do PDV sobem como `LOG_ERRO_PDV` (já mascarados) e ficam consultáveis no ERP em `GET /api/v1/sync/incidentes-pdv?lojaId=&dispositivoId=` (permissão SINCRONIZACAO_CONSULTAR). Tela no `cactus-erp-web`: Sincronização PDV > Incidentes dos PDVs (busca por protocolo, pilha expansível).
- Feito (G6, 2026-12-18): Relatório Z lista as vendas por forma de pagamento (antes era placeholder).
- PDV `ConsultaProdutoController` (consulta de produto): `buscarPorDescricao` ainda sem limite e hidratando entidades; migrar para `PesquisaProdutoRepository` (ver ROADMAP do PDV, "Performance da tela de pesquisa", 2026-12-19). Validar a tela F11 com janela real (debounce/thread virtual) quando houver um teste JavaFX.

## ERP web — passada de design do shell (2026-12-20)
- Feito: menu em gaveta < 992px, cabeçalho fixo com busca larga (⌘K/Ctrl K), avatar com iniciais, link "pular para o conteúdo", foco visível, tokens de texto AA, `colorInfo` azul, KPIs sem borda arco-íris + teclado, `prefers-reduced-motion`.
- Feito (2026-12-30): 404 já na marca (8848a727); tag roxa no escuro 3,4→5,7:1 (demais ≥4,5:1); 28 telas de inclusão sem estouro em 390px (CSS global de uma coluna); `MinhaSenhaModal` com timeout folgado. Telas de edição/detalhe não foram auditadas. Com a máquina carregada o vitest pode falhar ao subir workers (usar `--pool=threads --maxWorkers=2`).

## Loja virtual — QA ao vivo da compra (2026-12-22)
- [x] 2026-12-22 BUG (corrigido, `cactus-loja-web/src/lib/loja-do-host.ts`): em Server Actions (carrinho, "Comprar agora", etc.) o `host` chega como `localhost:3000`, então a loja caía na padrão (`LOJA_SUBDOMINIO`, cactus-tech). Resultado: na mercadinho, ao adicionar ao carrinho a página mostrava a marca Cactus Tech e a compra podia ir para a loja errada. Agora o host sai de `x-forwarded-host` antes do `host`. Verificado com 24 fluxos (2 lojas × PIX/cartão aprovado/cartão recusado/boleto × 1440, 390 e 390 escuro) e build de produção.
- [ ] 2026-12-22 Pedidos de teste criados pela QA (e-mail `qa.*@demo.cactus`): algumas compras da mercadinho foram gravadas na cactus-tech antes do fix acima. Apagar/cancelar esses pedidos no ERP (só os de teste) antes de qualquer relatório.
- [x] 2026-12-22 Pedido recém-confirmado por PIX (demo "Já paguei"): o cabeçalho ainda mostra "Situação: Aguardando pagamento" ao lado do painel "Pagamento confirmado!" (visto em screenshot logo após a confirmação, desktop e mobile). Provavelmente o `router.refresh()` ainda não terminou; conferir se persiste depois de alguns segundos e, se persistir, atualizar a situação no próprio painel. **Feito (2026-12-22):** `SituacaoPedido` (client) escuta o evento do `PagamentoPedido` e mostra "Pagamento confirmado" na hora; teste `situacao-pedido.test.ts`.
- [x] 2026-12-22 `tests/e2e/ajudas.ts` procura `.cartao h3 a`, seletor que não existe mais na listagem (o link do produto está em `.cartao a[href^="/produtos/"]`). Os testes e2e de carrinho/checkout que usam o helper quebram por isso; trocar o seletor e rodar `npm run test:e2e`. **Feito:** seletor trocado também em `seo.spec.ts`; expectativa da meta description relaxada (tagline da loja); `npm run test:e2e` verde.
- [x] 2026-12-22 Cupom recusado no checkout: a mensagem única "Cupom inválido, vencido, esgotado ou abaixo do valor mínimo do pedido" não diz qual é o motivo. Separar os motivos na API (`detail`) para o cliente entender o que fazer (ex.: "faltam R$ X para o cupom"). **Feito:** `CupomLoja.motivoRecusa` + `detail` específico (inexistente, inativo, vencido, esgotado, não vale p/ itens, "Faltam R$ X"); `CupomIntegrationTest` cobre; storefront já exibe o `detail`.

## Certificado A3 em homologação (2026-12-23)

> **USO AUTORIZADO SOMENTE EM HOMOLOGAÇÃO (tpAmb=2). Produção proibida sem nova autorização expressa do titular.** Empresa de teste (certificado A3 de familiar); sem dados do titular nem PIN no repositório. Plano completo, pré-requisitos e matriz de cenários HML-*: `docs/claude/homologacao-certificado-a3.md`.

- [~] A3-01 Suporte a A3 no `fiscal-service` — **código e testes prontos (2026-12-23)**: `ProvedorCertificado` (A1_ARQUIVO, WINDOWS_MY, PKCS11) por alias, PIN nunca em config, 1 tentativa/operação, PIN recusado bloqueia o alias no processo. **Falta** validar com token real em homologação (assinatura/mTLS via SunMSCAPI e driver; depende do humano com o token).
- [x] A3-02 Trava "somente homologação" por alias — feito (2026-12-23): `somente-homologacao` (padrão true p/ A3), 422 `FISCAL_CERTIFICADO_SOMENTE_HOMOLOGACAO` na camada de serviço (emitir/cancelar/CC-e/inutilizar) e em `NfeConfigFactory` (antes de abrir o token); desligar exige `justificativa-liberacao-producao` + log de auditoria. HML-SEG-01 coberto por teste. **Escopo: só NF-e direta** (NFC-e/CT-e/MDF-e/NFS-e passam por ACBr Monitor e ainda não consultam a trava).
- [x] A3-02b Trava "somente homologação" nos caminhos ACBr Monitor (NFC-e, CT-e, MDF-e emissão/encerramento/cancelamento, NFS-e) — feito (2026-12-23): `TravaSomenteHomologacao.verificarViaAcbr` recusa produção para empresa A3 (certificado do ACBr é desconhecido), testes unitário + Testcontainers com ACBr mockado. DFe distribuição/manifestação (A3-07) já nasceu atrás da trava; PDV tem ACBr próprio, fora do escopo.
- [x] A3-03 Seed da empresa de teste + configuração fiscal em banco LOCAL — executado em 2026-12-31 (`tools/homologacao/seed_empresa_teste.py --executar`; dados fictícios de venda por `testar_nfe_homologacao.py preparar`). CSC/idCSC (NFC-e) ainda não informados.
- [~] A3-04 NF-e (HML-NFE-01..09) — **executado em 2026-12-31 na SEFAZ-SP de homologação**: 01 (100), DANFE, 03 (409 no ERP; 204 reconciliado, 100), 04 (135), 07 (135, nSeqEvento 1 e 2) e 06 (DISPENSADA em SP) OK. **HML-NFE-02 falhou (nota 9002 autorizada) por defeito do ERP**: o cadastro descartava em silêncio a IE de pessoa física, então o XML saiu com indIEDest=9 (válido). Corrigido (IE de produtor rural gravada, V24, + campo nas telas; IE "ISENTO" não vai mais como contribuinte). **Falta**: reiniciar cadastro-base e fiscal; repetir só o 02 (rodar `preparar` e remover `HML-NFE-02` de `envios` e `ie` de `notas` no estado.json); opcionalmente cancelar a 9002 (prazo de 24 h). Pulados: status do serviço, 05, 08, 09. Depois: apagar o usuário temporário `e2e.fluxo`.
- [~] A3-05 NFC-e em SP — **pronta para homologar (2026-12-31)**: PDV usa QR Code v3 (sem CSC), XML validado no XSD com certificado de teste, contingência offline e cancelamento prontos (573/218 confirmados pela consulta da chave); certificado sem gravar senha (`cactus-pdv/executar-pdv-nfce.ps1`, `CERTIFICADO_NFCE.md`). Loja: CSC na empresa e no ACBrMonitor. **Falta** (dono): certificado, IE credenciada, série, CSC (só Loja), cadeia TLS e rodar HML-NFC-10..12; o XML da Loja é montado pelo ACBr e não dá para validar no XSD sem ele.
- [~] A3-06 CT-e e MDF-e — **decisão (2026-12-23): biblioteca Java.** Não existem artefatos `wmixvideo/mdfe` nem `wmixvideo/cte` no Maven Central (404); os pacotes `mdfe3` e `cte400` vivem **dentro** de `com.github.wmixvideo:nfe`, que subimos de 5.1.11 para **5.1.17** (o `mdfe3.webservices.WSFacade` de emissão só veio na 5.1.17). A `java-mdfe` da swconsultoria (última versão em 2019, Java 8 + Axis2) foi descartada. **MDF-e e CT-e migrados**: portas `EmissorMdfe`/`EmissorCte` com `SefazEmissor*` (padrão: recepção síncrona, duplicidade 204 reconciliada por consulta; MDF-e também encerra 110112 e cancela 110111) e `AcbrEmissor*` como fallback por `cactus.fiscal.mdfe.provedor` / `cactus.fiscal.cte.provedor` = `acbr` (env `CACTUS_FISCAL_MDFE_PROVEDOR` / `CACTUS_FISCAL_CTE_PROVEDOR`); trava somente-homologação em ambos (`NfeConfigFactory.criarMdfe/criarCte` e `verificarViaAcbr`). `CteDocumentoBuilder` (leiaute 4.00, rodoviário, normal): ICMS00/45/90 no regime normal e `ICMSSN` quando CRT 1/4; CST 20/60 recusados com 422 (faltam redução de base/ST no `CteCabecalho`); sem CST: 00 se há alíquota, 40 se não. Testes com `WSFacade` mockado e XSD do documento assinado (certificado descartável): `SefazEmissorMdfeTest` (12), `SefazEmissorCteTest` (12) + trava em integração. **Falta**: (1) premissas do MDF-e a validar na SEFAZ de homologação: `tpTransp=1` (ETC), `tpRod=06`, `tpCar=02`, sem seguro/CIOT/vale-pedágio; (2) CT-e: **infDoc feito** (NF-e por chave ou "outros", nunca misturados — o XSD é uma escolha; sem documentos o CT-e é recusado com 422; sem informar, usa a NF-e AUTORIZADA da venda) e **cancelamento 110111 feito** (`EmissorCte.cancelar`, `POST /api/v1/ctes/{id}/cancelar`, só AUTORIZADA, até 7 dias, sem MDF-e ativo; migration V18; ACBr fallback recusa com 422); **expedidor, recebedor, tomador (os 5, incl. `toma4`) e cobrança (fatura/duplicatas) feitos** (2026-12-26, migration V23; partes são clientes do cadastro, cadastro incompleto ou duplicatas ≠ líquido dão 422; prestação começa no expedidor e termina no recebedor; fallback ACBr recusa; `fiscal.d.ts` atualizado à mão, regenerar na próxima subida); ainda faltam NF modelo 1 e DC-e no infDoc, IBS/CBS do CT-e, CST 20/60; o 4.00 não tem placa/lotação/data prevista no grupo rodoviário (campos do `CteCabecalho` ficam sem uso na SEFAZ); (3) HML-MDFE-01/02 e HML-CTE-01/02 com token (humano) ou registrar "empresa não credenciada". **2026-12-31:** eventos (cancelamento de CT-e, encerramento e cancelamento de MDF-e) capturados do envelope real da biblioteca, assinados com certificado autoassinado e validados no XSD, sem rede (`CteMdfeEnvelopeSefazTest`); roteiro `tools/homologacao/testar_cte_mdfe.py` (só localhost, tpAmb=2). Falta só a execução contra a SEFAZ (humano + credenciamento). **Execução em HML (2026-12-31, A1, tpAmb=2):** CT-e transmitido à SEFAZ: 1º envio cStat **646** (xNome do remetente em homologação); 2º envio (nomes de teste no cadastro, razão social restaurada depois) cStat **531** (faltava `vTotDFe`, da Reforma Tributária). Não houve cStat de falta de credenciamento. As duas correções estão no `CteDocumentoBuilder` com teste, **sem efeito no serviço no ar**: rebuild e reinício do `fiscal-service`, depois gerar um CT-e novo (o de rascunho também serve) e rodar `testar_cte_mdfe.py`. Cancelamento de CT-e e MDF-e (emissão/encerramento/cancelamento) não executados: dependem de um CT-e AUTORIZADO.
- [x] A3-06b QR Code do CT-e/MDF-e (rejeição 850) e revisão contra o MOC (2026-12-31): `infCTeSupl`/`infMDFeSupl`; `gTribSN` para Simples (NT 2026.005, rejeição 1101); tomador "ISENTO" (481/482/617); CFOP pelo trajeto (519/524/908); RNTRC/peso com 422 claro; MDF-e sem `tpTransp` (745) e com seguro, produto predominante, CIOT, contratante e, na lotação, NCM, CEPs e pagamento (698/699/725/684/578/301/302/726); migration `V27`; formulário do MDF-e no web; encerramento confere UF e data (614/615); cStat 228 reconcilia por consulta. Validado em XSD, **nada transmitido**. Detalhe em `docs/claude/homologacao-certificado-a3.md`.
- [ ] Fiscal (contador): alíquotas efetivas de IBS/CBS do Simples no CT-e (`cactus.fiscal.cte.simples-nacional.percentual-ibs/percentual-cbs`; sem valor, homologação envia 0 e produção recusa) e o `cClassTrib` (fixo `000001`).
- [x] CT-e regime normal: `IBSCBS/gIBSCBS` e DIFAL `ICMSUFFim` (2027-01-01, validado em XSD, **nada transmitido**). IBS/CBS com CST 000/cClassTrib 000001 e alíquotas do cadastro; `vTotDFe` soma IBS+CBS a partir de 2027 (NT 2026.004). DIFAL: base única (como na NF-e), alíquota interna e FCP da UF de destino informados na geração do CT-e (tela e API; sem eles 422). Detalhe em `docs/claude/fiscal-tributario.md`.
- [ ] Fiscal (contador), CT-e regime normal: (a) deduzir PIS/COFINS da base de IBS/CBS (o CT-e do ERP não os calcula; hoje base = prestação − ICMS − DIFAL − FCP); (b) confirmar base única ou dupla do DIFAL por UF, e alíquota interna/FCP de cada destino; (c) cClassTrib fixo 000001.
- [ ] **CT-e regime normal em PRODUÇÃO recusa desde 01/01/2027** enquanto o cadastro não tiver a alíquota de 2027 (`aliquota_ibs_cbs_vigencia`; CBS 2027 não confirmada). Homologação usa IBS 0,05+0,05 e CBS 0,9 (regra de teste da NT 2026.004).
- [x] NF-e/NFC-e do Simples: `gTribSN` conferido na NT 2026.005 v1.01 (2027-01-01). Em produção desde 14/12/2026 só as regras dos totais (1275/1276/1277/1284), que só disparam se algum item levar o grupo; não há regra que exija o grupo no item, e o ERP não o envia (sem rejeição hoje).
- [x] 2027-01-02 NF-e do ERP e NFC-e do PDV do Simples: `cAtivSN` e `gTribSN` implementados, **desligados por padrão**, validados no XSD PL_010i v1.03, nada transmitido. Prazo confirmado em fonte oficial: **01/03/2027** para optantes sem regime regular (Ato Conjunto RFB/CGIBS 7/2026, DOU 13/11/2026, e cronograma da Receita com o Ato 27/2026); leiaute NT 2026.005 v1.01. Detalhe em `docs/claude/fiscal-tributario.md`.
- [ ] **Antes de 01/03/2027: obter do contador e ligar** (`cAtivSN`/`gTribSN`): código `cAtivSN` (01 a 04, 90) e exceções por NCM; alíquotas efetivas IBS/CBS por vigência (mudam com o RBT12); CST/cClassTrib dos produtos do Simples; opção ou não pelo regime regular; confirmar a base do `gTribSN` (adotada `vProd − vDesc + vFrete`; a NT não define), o tratamento de CST 400/410 (hoje sem `gTribSN`) e de redução de alíquota (não aplicada ao Simples). ERP: `cactus.fiscal.ibs-cbs.simples-nacional.*` (`CACTUS_FISCAL_SN_IBS_CBS=true`); PDV: `cactus.pdv.fiscal.ibs-cbs.simples-nacional.*` (`CACTUS_PDV_SN_IBS_CBS=true`), reempacotar. Testar em homologação antecipando `inicio`.
- [ ] **NFC-e da Loja Virtual (fiscal-service via ACBr) ainda sem `cAtivSN`/`gTribSN`**: o `ACBrNFe.IniReader.pas` (master, visto em 2027-01-02) não lê esses campos; aguardar o ACBr ou passar a NFC-e da loja para a emissão direta. A NF-e de pedido da loja já leva. Prazo 01/03/2027.
- [ ] Simples, casos não cobertos: CRT 3 com opção pendente (`tpRegimeIBSCBS` 2 a 4) no ERP; CRT 2 e regime regular no PDV (e o PDV não tem alíquota regular de 2027); `cAtivSN` como campo do produto, se as exceções por NCM não bastarem; evento 412140 (gerado pelo Fisco) não é lido.
- [x] MDF-e: excluir rascunho/rejeitado (`DELETE /api/v1/mdfes/{id}`, botão no detalhe) libera os CT-e; `tpRod`/`tpCar` configuráveis na geração (padrão 06/02). `ERRO` não se exclui (pode ter sido autorizado). Migration fiscal V28.
- [~] A3-07 Manifestação do destinatário e distribuição DFe por NSU (HML-DFE-01/02) — **código, testes e tela prontos (2026-12-23)**, sem certificado e sem SEFAZ: `/api/v1/dfe/*`, migration V17, controle de NSU por empresa+ambiente com intervalo mínimo de 1h após 137/656, manifestação 210200/210210/210220/210240 idempotente, job agendado DESLIGADO por padrão, tela `/fiscal/dfe`. **Falta** executar HML-DFE-01/02 contra a SEFAZ de homologação com o token (humano). Detalhes em `docs/claude/homologacao-certificado-a3.md`. **2026-12-31:** HML-DFE-01 OK (cStat 137, sem documentos). Falta HML-DFE-02 (exige NF-e de terceiro destinada à empresa).
- [x] A3-08 Catálogo de rejeições cStat com mensagens amigáveis — feito (2026-12-23, 5aa180d): `CatalogoRejeicoesSefaz` (~65 cStat), campo `orientacao`, `GET /api/v1/catalogo-rejeicoes-sefaz`.
- [ ] A3-09 Validação IBS/CBS contra SEFAZ homologação (HML-IBS-01/02) — exige CRT 3; empresa ME/Simples limita (ver doc, seção 2).
- [~] A3-10 DANF-E/DANFCE (2026-12-31): PDV passou a imprimir o DANFE NFC-e térmico com QR (antes saía "cupom não fiscal"), DANFCE em PDF da Loja completado (totais, pagamento, consumidor; URLs oficiais por UF/ambiente) e ambos conferidos por render. **Falta** conferir com nota autorizada em HML e em impressora física; valor aproximado dos tributos (Lei 12.741) depende da tabela IBPT. **DANF-E de NF-e conferido visualmente (nota autorizada em HML, 2026-12-31); os 7 defeitos foram corrigidos no código com testes e XSD (2026-12-31):** nome do destinatário, protocolo com data/hora, origem, frete e informações complementares vêm do XML autorizado; CNPJ/CPF/CEP (IE só SP) mascarados; coluna O/CSOSN; texto do Simples também no `infCpl`; valor total em quadro; venda a prazo passa a levar `cobr` (fatura/duplicatas) no XML e no DANF-e. **Falta:** reiniciar o `fiscal-service`, emitir nota nova em HML (de preferência a prazo) e conferir o PDF. Limites: a fatura só sai se as parcelas fecham com o total da NF-e e nenhuma vence antes da emissão (ex.: IPI/ST cobrados à parte ficam sem fatura); NF-e de pedido da loja não leva fatura.
- [x] MDF-e de CARGA PRÓPRIA (`tpEmit=2`) a partir de NF-e autorizadas, sem CT-e (2027-01-02): `POST /api/v1/mdfes/carga-propria`, `GET /api/v1/mdfes/nfes-disponiveis`, tela Fiscal > MDF-e > "Carga própria (NF-e)", migration fiscal V30. Sem seguro, CIOT, contratante, pagamento e `tpTransp` (não exigidos com veículo próprio); uma NF-e leva `infLotacao` (CEPs e NCM); destino e peso vêm do `nfeProc`; NF-e em MDF-e ativo não pode ser cancelada. QR Code, encerramento e cancelamento são os mesmos do MDF-e com CT-e. XSD nos testes, **nada transmitido**. Teste: `testar_cte_mdfe.py nfe <id> gerar-mdfe --executar ...` e depois `mdfe <id> emitir --executar`.
- [ ] MDF-e carga própria, falta: executar contra a SEFAZ de homologação (confirma `infLotacao` com uma única NF-e e ausência de CIOT/seguro); a NF-e do ERP sai com `modFrete=9` sem transportadora e, numa entrega própria, o correto é `modFrete=3` (ajustar na NF-e; contador confirma); só viagem dentro da UF (interestadual precisa de `infPercurso`); sem reboque (cavalo mecânico), NF-e de devolução e proprietário de veículo de terceiro.
- [ ] A3-11 Evidências de teste anexadas sem dados reais (chave mascarada, XML sem dados do titular).

## Produção (PCP) e custos industriais (2026-12-24)

Análise, padrões adotados e detalhe de cada item: `docs/claude/producao-pcp.md`.

- [x] PRD-01 `producao-service` (porta 8097) + permissões (V21 seguranca) + deploy. (2026-12-24)
- [x] PRD-02 Ficha técnica multinível (rendimento, perda, versão, unidade, vigência, bloqueio de ciclo), API `/api/v1/fichas`. (2026-12-24)
- [x] PRD-03 Custo previsto (custo médio via `/saldos/custo-medio`, reserva no cadastro, incompleto sinalizado), simulação e histórico. Gravação manual em `Produto.valorCusto` pelo botão "Gravar custo no produto" da ficha (`PATCH /produtos/{id}/custo`; histórico em `produto_preco_historico`, custo visível só com `CUSTO_CONSULTAR`). Não conferido em navegador; reiniciar o cadastro-base-service. (2026-12-29) Navegador (2026-12-31): custo e histórico vistos; "Gravar custo no produto" não clicado.
- [x] PRD-04 Formação de preço (perfis, markup divisor, sugerido x atual, margem; soma ≥ 100% recusada). (2026-12-24)
- [x] PRD-05 Telas (menu Produção): fichas, árvore de custo com simulação e histórico, perfis e preço sugerido com "aplicar no produto", imprimir e CSV. (2026-12-24) Pendente: conferir as telas em navegador contra o serviço no ar (rodar `provisionamento-mysql-local.sql` para criar `cactus_producao`). Navegador (2026-12-31): ficha criada e editada, árvore de custo, simulação, perfil, preço sugerido e histórico OK; "aplicar no produto", imprimir e CSV não clicados. `cactus_producao` continua sem usuário no MySQL local (rodar o provisionamento).
- [x] PRD-06 Ordem de produção: estados, empenho lógico e telas. (2026-12-24) Geração por pedido/estoque mínimo atendida pelo MRP (PRD-15). Pendente: conferência em navegador. Navegador (2026-12-31): criar, liberar (com falta), cancelar e concluir OK.
- [x] PRD-07 Apontamento (consumo real, refugo, parcial), saga idempotente no estoque, estorno e custo real de material. (2026-12-24)
- [x] PRD-08 Lote, validade e rastreabilidade: lote/validade do acabado no apontamento, lotes dos insumos e rastreio por lote (Estoque → Lotes → Rastrear: saldo, movimentos até a venda e insumos; `GET /api/v1/lotes/{id}/rastreio`). Limite: insumos são da ordem inteira (ligados pela observação da OP), não de cada apontamento; venda aparece como origem #id, sem cliente. Não conferido em navegador. Reiniciar o controle-estoque e o seguranca-service (escopo ESTOQUE_GERENCIAR do producao-service). (2026-12-28) Navegador (2026-12-31): apontamento com lote e rastreio OK; o apontamento dava 500 (corrigido).
- [x] PRD-09 Custo real x previsto por componente (material, mão de obra, máquina, indiretos) no detalhe da OP; máquina e indiretos são parcelas do custo/hora do centro (producao V9). Rateio de indiretos é só por hora de centro; ordens antigas ficam inteiras em mão de obra. Sem teste em navegador. Reiniciar o producao-service. (2026-12-28) Navegador (2026-12-31): quadro visto com apontamento real.
- [x] PRD-10 Painel de chão de fábrica (Produção → Painel): ordens planejadas, liberadas e em produção por urgência, atraso, progresso, liberar e apontar em botões grandes, atualização a cada 30 s. Só web; sem teste em navegador. (2026-12-26) Navegador (2026-12-31): colunas e ordens liberadas OK.
- [x] PRD-11 Montagem na venda (ERP, PDV via sync, loja no modo canal): a venda baixa os insumos (ficha "montagem na venda"; sem ficha, os componentes do kit) e o estorno/devolução devolve. A baixa manual de kit saiu. (2026-12-26) Reiniciar estoque, produção e segurança.
- [x] PRD-11a Loja e sync do PDV recebem o que os insumos permitem montar (menor quantidade inteira, descontando reserva/bloqueio, por empresa; loja por depósito). Publicar/trocar ficha só chega ao PDV pelo saldo quando um insumo se movimentar. O MRP segue vendo o saldo próprio. (2026-12-26) Reiniciar controle-estoque e sincronizacao.
- [~] PRD-11b Feito: botão "Republicar montagens" (Fichas técnicas; `POST /api/v1/fichas/republicar-montagem`) reenvia ao estoque fichas salvas antes da PRD-11. Devolução/cancelamento do PDV usa a composição do item vendido (estoque V16; reiniciar controle-estoque e sincronizacao, reempacotar o PDV). Falta rodar o botão uma vez por empresa, adicionais/remoções por item e devolução por NF-e (segue a composição atual). Reiniciar produção. (2026-12-28)
- [x] PRD-11c Removido o código web sem uso da baixa de kit (api, queries, tipos e contrato; `estoque.d.ts` editado à mão). Sobra só um comentário citando `baixarKit` em `ProdutoKitComponente`. (2026-12-28)
- [x] Teste `enviarEReceberATransferenciaEmParaleloMoveOEstoqueUmaVezSo` falhando no estoque (fluxo novo de transferência). Corrigido no commit a0da662.
- [x] PRD-12 Sync PDV do produto fabricado: a conclusão do apontamento grava o custo unitário real no cadastro (`PATCH /produtos/{id}/custo`), e o PDV o puxa; saldo já sincronizava. Custo incompleto não é gravado; estorno e falha do cadastro (só log) não regravam. Lote/validade ficam fora: o PDV não tem essas colunas. Reiniciar cadastro-base, produção e segurança. (2026-12-26)
- [x] PRD-13 Contabilização da produção (consumo, entrada do acabado, estornos; regras PRODUCAO_CONSUMO/PRODUCAO_ENTRADA por empresa). Falta o CMV na venda.
- [x] PRD-14 Centros de trabalho (capacidade, custo/hora), roteiro por ficha, custo de operação no previsto e na OP, apontamento de tempo. Mão de obra/máquina contabilizada pela regra PRODUCAO_TRANSFORMACAO (sem regra: aviso, a entrada do acabado aguarda e o reprocessar conclui). Carga aberta e dias de carga por centro na tela de centros (2026-12-28, reiniciar producao). Falta programar datas pela capacidade.
- [x] PRD-15 MRP simples (Produção → MRP, `GET /api/v1/mrp?empresaId`): vendas em rascunho, OPs abertas e mínimo/ponto de pedido, ficha multinível, menos disponível, OPs e compras pendentes; aprovação gera OPs e requisição. Fora: faseamento por data e lead time, orçamentos aprovados e pedidos da loja virtual; requisição ganhou empresa (V5 compras; listagem restrita à empresa ativa; antigas sem origem única ficam "Sem empresa" e seguem descontadas no MRP, com aviso). Sem teste ao vivo.
- [~] PRD-16 Industrialização por terceiros. Feito: controle de remessa/retorno parcial com saldo e prazo (Produção → Material em terceiros, `/api/v1/remessas-terceiros`), sem NF-e e sem movimentar estoque. Falta (depende do fiscal): NF-e de remessa/retorno (CFOP 5901/5902/5124), custo do serviço e vínculo com a OP/Bloco K. Sem teste em navegador. Reiniciar o producao-service. (2026-12-28) Navegador (2026-12-31): remessa e retorno parcial OK.
- [x] PRD-17 Controle de qualidade: plano por produto/empresa; entrada de produção ou compra entra em quarentena (bloqueio de saldo), aprovar libera, reprovar descarta como perda (Estoque → Controle de qualidade, estoque V10). Não conferido em navegador/serviço no ar. Reiniciar o controle-estoque. Navegador (2026-12-31): plano de inspeção não salvava (400, corrigido); aprovar/reprovar não exercitados.
- [x] PRD-17 pendências: checklist (cada linha das instruções) e amostragem (%) no plano de inspeção; o bloqueio de quarentena guarda o lote, o descarte baixa dele e o FEFO não o consome (estoque V15). Não conferido em navegador. Reiniciar o controle-estoque. Navegador (2026-12-31): só o formulário do plano; checklist/amostragem na inspeção não exercitados.
- [~] PRD-18 SPED Bloco K. Feito: prévia mensal de K230/K235 pelos apontamentos (Produção → Prévia do Bloco K, `GET /api/v1/bloco-k`, CSV). Falta: validar obrigatoriedade/leiaute com o contador, K200/K220/0210 e o arquivo do SPED. Sem teste em navegador. Reiniciar o producao-service. (2026-12-28) Navegador (2026-12-31): prévia com K230/K235 OK; CSV não clicado.
- [x] PRD-19 Alergênicos, tabela nutricional e etiquetas (aba Rotulagem do produto; `GET/PUT /produtos/{id}/rotulagem`).
- [ ] PRD-19 validação com responsável técnico: %VD (IN 75), critérios e desenho oficial (lupa) do "alto em" (hoje marcação manual), regras de arredondamento/valores não significativos, leiaute e fonte mínima da tabela, texto e lista de alergênicos (RDC 727/2022), lactose.
- [x] PRD-20 BI > Produção (`GET /api/v1/indicadores/producao`): refugo, rendimento, desvio previsto x real, CMV e margem (custo médio atual; custo só com CUSTO_CONSULTAR), tela com CSV. Não conferido em navegador/serviço no ar. Navegador (2026-12-31): indicadores com dados OK; CSV não clicado.
- [x] PRD-20 pendências: endpoint agregado `GET /api/v1/ordens/producao-por-produto` (BI deixa de fazer 1 chamada por ordem e não tem mais limite de 500); custo já oculto sem CUSTO_CONSULTAR e `MaisVendidosServiceTest` passando. Reiniciar producao e depois BI. (2026-12-28)
- [x] PRD-21 Alerta de margem (Produção → Perfis de preço, `GET /api/v1/precos/alertas?perfilId`, exige CUSTO_CONSULTAR): regra determinística, fichas ativas com lucro abaixo do alvo ao custo do momento (limite 200). Não conferido em navegador. Reiniciar o producao-service. (2026-12-26) Navegador (2026-12-31): OK.
- [x] PRD-21 aviso ativo de margem: coletor diário do mobile-bff (`CACTUS_MOBILE_MARGEM_CRON`, 07:30, exige `CACTUS_MOBILE_COLETOR_HABILITADO`) grava alerta `margem-baixa` (sem valores) e avisa por push; só empresas com aparelho inscrito ou histórico. Sem e-mail (só há Web Push). Não conferido com serviços no ar. Devolução a fornecedor com depósito inexistente agora é 422. (2026-12-28)
- [x] PRD-21 aviso de margem por e-mail (mobile-bff, `CACTUS_MOBILE_EMAIL_*`, destinatários por empresa, desligado por padrão, sem valores, sem retentativa; cliente SMTP foi para o `common`). Só testado com SMTP falso; só empresas atendidas pelo coletor (aparelho inscrito ou histórico). (2026-12-29)
- [x] PRD-21 sugestão no agentes-service: em Preço e margem, "Gerar pelas fichas" (`POST /api/v1/agentes/preco/sugestoes/gerar-por-ficha?perfilId`, tipo `MARGEM_FICHA`); preço calculado pelo producao-service, a IA só comenta (opcional), aceitar é manual. Sem rodada agendada; não conferido em navegador/serviços no ar. Reiniciar o agentes-service. (2026-12-29) Navegador (2026-12-31): botão e recusa "IA não habilitada" OK; geração não testada (IA desligada).

## Controle de estoque competitivo (2026-12-24)

Detalhe: `docs/claude/estoque-wms.md`.

- [x] EST-01 Importar XML (upload e a partir do DF-e): validação, fornecedor por CNPJ (cadastro assistido), prévia.
- [x] EST-02 De-para fornecedor x produto (cProd/GTIN, unidade, fator), com criação assistida do produto (NCM, CEST, GTIN).
- [x] EST-03 Confirmar: entrada no estoque com custo rateado, lote/validade do XML (rastro), contas a pagar pelas duplicatas, vínculo com pedido e divergências (quantidade/preço), atualização de custo e preço de compra, manifestação opcional. Saga com estorno.
- [x] EST-04 Telas: importar, conferir, divergências, histórico.
- [x] EST-05 Reserva real (vendas, loja, produção): disponível = físico − reservado.
  - Feito: `reserva_estoque` (V4 do estoque), `PUT/DELETE/GET /api/v1/reservas`, consumo pela saída com `reservaTipo`/`reservaOrigemId`, expiração; venda em rascunho (validade 7 dias) e ordem liberada reservam o que houver; PDV continua aceitando negativo.
  - Loja virtual mantém a reserva própria (carrinho/pedido) e já lê o disponível do ERP; pedido da loja não reserva no ERP (`PEDIDO_LOJA` previsto).
- [x] EST-06 Mínimo, máximo e ponto de pedido por depósito (vazio = mínimo do produto); lista de reposição e requisição de compra (Estoque > Ponto de pedido). Lista só pares com saldo ou parâmetro, até 500; pedido em aberto descontado na tela; mobile (MOB-01) segue por consumo; sem teste ao vivo.
- [x] EST-07 Vários códigos de barras/embalagens por produto, lidos no PDV, compras e inventário (com sync). Código único entre produtos; o GTIN principal vale 1. Inventário: leitura na tela web.
- [x] EST-07b Código de embalagem lido pelo fator: busca F11 do PDV e coletor/mobile (consulta, contagem online e offline, separação, tarefas). O controle-estoque não recebe código lido (quem resolve é o cadastro). Sem teste com coletor real (ver EST-15).
- [x] EST-08 Lote/validade/série por produto (cadastro, aba Preços e estoque) e FEFO automático na saída sem lote (estorno e transferência devolvem aos mesmos lotes; venda nunca bloqueada). Lote exigido no lançamento manual e no recebimento de compra; série só no manual. Entrada por XML exige lote/validade de produto controlado e a conferência permite digitá-los (2026-12-28; reiniciar gestao-compras). Produção também exige lote/validade no apontamento de produto controlado (2026-12-28; reiniciar controle-estoque). Pendente: inventário sem lote; sem teste ao vivo.
- [x] EST-09 Bloqueio, quarentena e avaria: saldo bloqueado com motivo, liberar ou descartar como perda; disponível = físico − reservado − bloqueado; PDV não é impedido (Estoque > Saldos). Sem controle por lote; coluna bloqueada no relatório PDF/Excel desde 2026-12-28; sem teste ao vivo.
- [x] EST-10 Endereços por depósito (cadastro na tela do depósito) e saldo por endereço (Estoque > Saldos). Opcional: o não endereçado é calculado; a baixa só reduz endereços quando passam do físico (dos mais antigos). Entrada não endereça sozinha (EST-11). Sem teste ao vivo; exige reiniciar o controle-estoque.
- [x] EST-11 Put-away sugerido e "Mover" (Estoque > Saldos, expandir a linha), coluna Localização e "Onde está?" na consulta de produto do PDV (`/api/v1/sync/saldos/localizacao`). Movimentação entre endereços não gera histórico. Sem teste ao vivo; exige reiniciar controle-estoque e sincronizacao e reempacotar o PDV.
- [x] EST-12 Separação e conferência de vendas confirmadas com leitor (/m > Separação, V10 no vendas): leitura gravada na hora, conclui só sem divergência, não mexe em estoque. Sem pedidos da loja virtual, sem registro de falta/motivo nem reabertura, sem permissão própria (usa VENDAS_VENDER); sem teste ao vivo. Exige reiniciar o vendas-service.
- [x] EST-13 Inventário cíclico por curva ABC e por endereço. Filtros opcionais na abertura: classe ABC (90 dias; sem saída = C), ruas e "sem contagem há N dias"; a contagem segue sendo o total do produto no depósito.
  - Corrigido (2026-12-26): no inventário por endereço, /m e o detalhe avisam para contar o TOTAL e listam os outros endereços do produto (sem quantidades; migration V13; inventários abertos antes não têm o aviso). Também: produtoNome no retorno de salvar plano de inspeção e aprovar/reprovar. Vale após reiniciar o controle-estoque-service.
- [ ] EST-14 (parcial) Feito: etiquetas de produto, lote e endereço (depósito > Endereços > Etiquetas) em SVG, A4 24/65 e bobina. Pendente: conferir a impressão em impressora e leitor reais.
- [ ] EST-15 (parcial) Tela mobile/coletor (PWA). Feito: consulta, transferência e contagem (/m > Contagem: inventário em contagem, leitor/câmera/digitação, sem saldo do sistema; só online). Conferência feita no EST-12. Contagem offline feita no MOB-03. Pendente: teste com coletor real. Contagem cega corrigida na API (2026-12-28): em inventário CEGA aberto, saldo e diferença só vão para quem tem `ESTOQUE_INVENTARIO_GERENCIAR` (vale também no relatório); nova permissão `ESTOQUE_INVENTARIO_CONTAR` (seguranca V23, sem papel: atribuir a quem só conta). A tela Saldos (`ESTOQUE_CONSULTAR`) ainda mostra o saldo a esse usuário. Exige reiniciar seguranca e controle-estoque. Validado por API (2026-12-28): usuário só CONTAR apontava (204) mas levava 403 ao listar inventários e depósitos; corrigido (lê sem saldo), reiniciar o controle-estoque. Corrigido (2026-12-28): `/produtos/identificacao` (só id, nome, códigos e unidade) atende quem só conta, sem abrir o cadastro; reiniciar o cadastro-base.
- [x] REL-04/05/06 e INO-07/09/12 conferidas no navegador (2026-12-29), junto com OS encerrar/reabrir, alçada/usuário do vendedor, CRM previsão, BI margem e filiais, devolução a fornecedor (só o modal), cotação por link (resposta enviada), contador (ZIP e resumos) e loja: avaliações e carrinhos abandonados. Corrigidos: colaborador aparecia como id na edição do vendedor; contador sem empresa padrão (botões travados); campos sem rótulo na cotação pública. Não vistos: sino/alertas (mobile-bff 8095 fora do ar), INO-09 com itens sugeridos (base sem risco).
- [x] EST-16 Indicadores em BI > Indicadores de estoque (giro, cobertura, ruptura, acuracidade, perdas, valorização na data). Sem validação ao vivo (reiniciar o business-intelligence). Carga diária `estoque_diario` (valor e CMV por empresa, BI V4) com gráfico de valorização e giro mensal; reprocessar data passada não sobrescreve mais o snapshot. Histórico de valor começa na primeira carga (posição do horário do ETL); sem validação ao vivo, reiniciar o business-intelligence. Endpoint agregado `GET /api/v1/indicadores/estoque/base?empresaId&de` no controle-estoque (depósitos ativos, inventários finalizados e perdas numa chamada; teto com aviso `truncado`; custo oculto sem CUSTO_CONSULTAR). BI passou a usá-lo (2026-12-28). Exige reiniciar controle-estoque e business-intelligence; sem validação ao vivo.
- [x] EST-17 Consignação e estoque em poder de terceiros (Estoque > Consignação, V12): enviada sai do saldo e volta na devolução; recebida só entra no saldo no acerto. Sem NF-e de remessa/retorno nem financeiro no acerto; parceiro em texto livre; produto recebido não acertado não aparece no saldo; sem teste ao vivo. Exige reiniciar o controle-estoque.
- [x] EST-18 Visão consolidada no ERP: `GET /api/v1/saldos/produto/{id}/filiais` e quadro "Todas as filiais" em Saldos (ao filtrar o produto). Exige reiniciar seguranca e controle-estoque; em servidor, `CACTUS_SEGURANCA_BASE_URL` (já no compose).
- [x] EST-18b "Tem em outra loja?" no PDV (Consulta de produto): `GET /api/v1/sync/saldos/outras-lojas`, só token de caixa; a loja enxerga filiais com a mesma raiz de CNPJ, só quantidade disponível. Exige reiniciar o sincronizacao-service e reempacotar o PDV.
- [x] EST-18c controle-estoque limita o usuário à empresa ativa do token (`EscopoEmpresa`); token de serviço sem restrição. Lotes são por produto (globais); transferência ainda aceita destino em outra empresa (a tela não lista mais depósitos de fora: tratar no EST-19). Exige reiniciar o controle-estoque.
- [x] EST-18d Isolamento por empresa em vendas, financeiro, compras, fiscal, contabilidade, produção, BI e mobile-bff (e destino de transferência no estoque). Exige reiniciar esses serviços.
- [x] EST-18e Isolamento por empresa em cadastro (/empresas/{id}), OS, sincronização e loja virtual (agentes já tinha); CRM e GED não têm empresa no modelo. Exige reiniciar os 4 serviços.
- [x] EST-18f Registros filhos (baixas, cheques, extratos, itens, sagas) validam a empresa pelo pai; CRM e GED seguem compartilhados entre empresas (sem empresa no modelo), assim como orçamentos, vendedores e de-para. Exige reiniciar vendas, financeiro, compras, contabilidade, fiscal e produção (migrations de saga).
- [x] EST-19 Transferência entre filiais (controle-estoque + web): solicitar, aprovar, separar, enviar, receber com conferência/divergência. Exige reiniciar o controle-estoque (V8). Transferências SOLICITADAS antigas passam a exigir aprovação e separação. Falta não volta à origem (fica registrada); sem permissão própria para aprovar. A separação reserva o saldo na origem (2026-12-28).
- [ ] EST-19b NF-e de transferência (DECISÃO DO CONTADOR; nada é emitido): destacar ICMS ou só transferir crédito (ADC 49 / LC 204/2023), base de cálculo, IBS/CBS, tratamento da divergência, CFOP 5152/6152 (ou 5409/6409 com ST) e entrada 1152/2152. `GET /api/v1/transferencias/{id}/dados-fiscais` expõe empresas, produto, lote, quantidade e custo; a emissão ainda precisa de UFs (CFOP), dados fiscais/NCM do produto, transporte e de gravar a chave na transferência.
- [x] EST-20 Regras por filial. Já valia por depósito: mínimo/máximo, custo médio e endereço. Feito (2026-12-28): "Transferir antes" em Ponto de pedido (`GET /api/v1/pontos-reposicao/reposicao/entre-filiais`: só a sobra acima do ponto de pedido das outras filiais do usuário; a compra sugerida desconta); exige reiniciar o controle-estoque, sem teste ao vivo. Feito também: disponibilidade do produto por filial (chave na tela do produto; padrão disponível; no PDV da filial o produto vai como inativo); reiniciar cadastro-base (V22) e depois sincronizacao; sem teste ao vivo. Venda do ERP também bloqueia (2026-12-28: ao incluir item e ao confirmar; se o cadastro-base não responder, não bloqueia; reiniciar vendas; sem teste ao vivo). Falta: valer na loja virtual; Compras > Sugestão ainda só linka para transferências.
- [~] EST-21 Venda ou retirada de outra filial: o item da venda aceita depósito de filial com estoque acessível ao usuário (reserva e baixa na origem; a filial vê em Reservas). Falta: NF-e/remessa entre CNPJs e acerto entre filiais (DECISÃO DO CONTADOR), aviso à filial de origem, sem teste ao vivo. Reiniciar vendas. (2026-12-28)

- [x] INO-01 Coletor no `mobile-bff-service` (desligado por padrão, `CACTUS_MOBILE_COLETOR_HABILITADO=true`): NF-e rejeitada, a pagar vencida/hoje e produto acabando; client `mobile-bff-service` só leitura; push com texto genérico. Variáveis repassadas no `deploy/docker-compose.yml` e `.env.example` (2026-12-30). Falta: teste com os serviços no ar; não desconta pedidos pendentes nem usa prazo observado/limiares do aparelho; fila do PDV fica só pelo web.
- [x] INO-02 Previsão de ruptura: `/api/v1/insights/ruptura` (média por dia da semana, 90 dias, confiança; sem data com menos de 14 dias ou 4 dias de venda) + coluna "acaba em N dias, peça até X" em Reposição. Feito (2026-12-30): dias em falta saem da média e o pedido em aberto entra na data prevista (`POST /insights/ruptura`, usado pelo web). Falta: sazonalidade anual, cobrir a tela mobile; relatório da central e vencimentos não somam pedidos. "Saldo em data" agora respeita FIFO (posição atual segue pela média ponderada).
- [x] INO-03 Pedido em um toque: `/compras/sugestao` (ponto de pedido + previsão, por fornecedor da última compra, `GET /api/v1/pedidos/ultimas-compras`), edita quantidade, gera pedido em rascunho ou requisição; saldo em outra filial só com link para transferências. Falta: teste com os serviços no ar (reiniciar gestao-compras), de-para/cadastro como fonte de fornecedor, atalho no celular.
- [x] INO-04 Mais vendidos e em alta/queda (BI `/api/v1/indicadores/mais-vendidos` + tela `/bi/mais-vendidos`, PDF/Excel): PDV + vendas ao vivo, por filial/canal/hora/dia da semana. Margem só com PRODUCAO_CONSULTAR, estimada pelo custo médio ATUAL (não o da data da venda); hora só PDV (venda B2B não tem hora). Loja virtual só entra se o pedido virar venda no vendas-service.
- [x] INO-05 Resumo diário do dono: cartão na tela Início (vendas de ontem, rupturas, saldos negativos) e push sem valores no `mobile-bff-service` (desligado; `CACTUS_MOBILE_RESUMO_HABILITADO`/`_CRON`, padrão 8h). Validade entrou no resumo e no coletor (alerta `validade-lote`: vencido ou até 7 dias, 2027-01-02). Falta: divergências de NF-e de entrada e teste com os serviços no ar.
- [x] INO-06 Validade e encalhe: `GET /api/v1/lotes/vencimento?empresaId&dias` (saldo por lote e depósito, vencidos incluídos) e aba "Vencendo" + sugestão em "Parado" na tela de reposição (promoção, transferência, devolução; só sugere), valor em risco só com CUSTO_CONSULTAR. Agentes usa a consulta nova (2026-12-26). Aviso no celular e no resumo diário feito (INO-05). Falta: sugestão de ação no celular, transferência considerando a venda de outras filiais.
- [x] INO-07 Lista de estoque baixo no celular (/m > Repor), ordenada por lucro perdido por dia (preço - custo do cadastro; sem CUSTO_CONSULTAR, pela venda), com pedir, transferir, adiar, ignorar e ajustar mínimo. Falta: ignorar é por aparelho; teste no aparelho.
- [x] INO-08 Tarefas para funcionários (aba "Tarefas" em `/m`, `/api/v1/tarefas` no `mobile-bff-service`): repor, contar, conferir entrada; atribuição, leitura de código e foto opcional. Push ao atribuir feito (2026-12-28): só aos aparelhos do responsável, texto genérico, descartado no silêncio ou com "Outros" desligado. Falta: teste no aparelho; conclusão não ajusta estoque nem recebe a compra; sem SEGURANCA_CONSULTAR o gerente só atribui a si ou deixa para qualquer um.
- [x] INO-09 Contagem cíclica sugerida (Estoque > Inventários > "Contagem sugerida", `GET /api/v1/inventarios/sugestao`): pontua saldo negativo, divergências, ajustes/perdas, curva ABC e tempo sem contagem; abre contagem cega só com os marcados. Falta: oferecer em /m. Exige reiniciar o controle-estoque.
- [x] INO-10 Perguntar ao estoque em linguagem natural (aba "Pergunte ao estoque", `POST /agentes/perguntar/estoque`; consultas fixas, sem IA responde por regras). Pendente: voz; consulta geral de vencimento no controle-estoque (hoje varre `/lotes`).
- [x] INO-11 Entrada pelo celular (/m, aba "Entrada"): chave do DANFE por câmera (code_128/QR) ou digitação, busca nas importações e no DF-e, ou envio do XML; abre a prévia existente.
- [ ] INO-11b OCR de foto da nota (sem chave legível nem XML): não implementado; exige serviço de OCR/visão e conferência item a item.
- [x] INO-12 Perdas suspeitas: aba em Reposição/validade (`GET /api/v1/insights/perdas-suspeitas`), 3+ perdas/ajustes para menos em 180 dias por produto, turno (hora do registro) e depósito; valor só com CUSTO_CONSULTAR. Falta: turno real do operador, teste ao vivo; reiniciar o controle-estoque. (2026-12-28)

## Relatórios de estoque e mobile (2026-12-24)

Regras: `docs/claude/estoque-relatorios-mobile.md`.

- [x] REL-01 Motor no `common.report` (MotorRelatorio + ReportEngine.gerarDinamico: filtros, 3 níveis, colunas, ordem, subtotais, PDF/XLSX/CSV) e permissão `CUSTO_CONSULTAR` (ADMIN/GERENTE; SUPERVISOR/OPERADOR deixam de ver margem). Sem endpoint ainda: aplicar nos relatórios de estoque no REL-03 (serviço restringe empresas/período antes; motor é em memória). V22 da segurança não testada em banco.
- [x] REL-02 Tela central em Estoque > Central de relatórios (`/estoque/relatorios`), visões salvas pessoais/da equipe e favoritas (V7 estoque), PDF/XLSX/CSV. Ficaram de fora: gráfico, Top N, agendamento (REL-06). Não testada no navegador nem a V7 em banco. Navegador (2026-12-31): PDF, XLSX, CSV e salvar visão OK.
- [x] Custo oculto sem `CUSTO_CONSULTAR` no controle-estoque (saldos, custo médio, movimentos, transferências, curva ABC e PDF/Excel); clients producao e BI ganharam a permissão (vale após reiniciar a segurança). O BI também oculta valor de estoque/curva ABC sem a permissão (conferido no código em 2026-12-28). (2026-12-26)
- [x] REL-03 Posição (atual/valorização, em data, reservado x disponível) e movimento (ficha, entradas, saídas, ajustes, perdas, transferências, devoluções); empresa do token, custo só com `CUSTO_CONSULTAR`. Faltam filtros de endereço (não há entidade), grupo/marca/fornecedor (dados do cadastro-base).
- [x] REL-04 Reposição (abaixo do ponto, sugestão/cobertura, ruptura) e giro (vendidos com ABC/XYZ, parados, por mês e hora) na central. Parâmetros fixos (90 dias, prazo 7, cobertura 30); só o primeiro filtra por depósito. Sem teste ao vivo; reiniciar o controle-estoque.
- [x] REL-05 Controle (inventários/divergências, acuracidade, lotes/validade, rastreabilidade, negativos) e auditoria por usuário na central. Faltam margem, ruptura/venda perdida e fornecedores (dados de vendas/compras, fora do controle-estoque). Sem teste ao vivo; reiniciar o controle-estoque. (2026-12-26)
- [x] REL-06 Exportação em segundo plano e agendamento (diário/semanal/mensal, 6h) na central de estoque, com download na tela (V14 estoque). Envio por e-mail não feito. Fila supõe uma instância do serviço. Não testada no navegador nem a V14 em banco. Navegador (2026-12-31): exportação "Uma vez" ficou Pronta; agendamento e botão de baixar não exercitados.
- [x] MOB-01 Início e estoque baixo (/m): fila de decisões, ordem por venda em risco/dia, pedir (requisição), transferir, mínimo e adiar 3 dias (só neste aparelho). Lista = sugestão de reposição por consumo (não pelo mínimo cadastrado); preço só dos 60 de maior saída; transferência só entre depósitos da empresa ativa e fica para enviar/receber; sem teste em celular com serviços no ar.
- [x] MOB-02 Mais vendidos e consulta por código (/m): aba Vendidos (hoje/semana/mês/ano, filial ativa, 30 primeiros) e Consulta com código de barras (digitação ou câmera via BarcodeDetector), preço e saldo por depósito. Sem endereço/lote; câmera sem teste em celular.
- [ ] MOB-03 (parcial) Tarefas, contagem e conferência offline. Feito: contagem, conclusão de tarefas (com foto) e conferência/separação (fila no aparelho, envia ao reconectar, sem duplicar; recusado fica na tela; reenvio idêntico aceito por mobile-bff e vendas). Criar/cancelar tarefa exige rede. App abre sem rede (2026-12-29: sw.js guarda só os arquivos do build, nunca resposta de API; versão nova assume ao fechar as abas; provado no Chromium com o servidor desligado). Token vencido sem rede não desloga (2026-12-29: só a recusa do servidor encerra; renova ao reconectar; backend segue recusando token vencido). Sem rede, reabrir volta à empresa padrão. Pendente: teste em celular.
- [x] MOB-04 Notificações e preferências (/m > Alertas > Notificações): tipos, silêncio e agrupamento por usuário e empresa; aviso retido sai somado depois (só o que continua aberto) e o resumo retido sai ao fim do silêncio. Validade avisa desde 2027-01-02 (categoria Estoque). Sem fonte para divergência em push próprio e pedido a aprovar; sem teste em celular.

## NF-e → estoque/financeiro (2026-12-24)
- [x] Devolução AUTORIZADA devolve estoque e abate os títulos da venda; ICMS-ST vira título `VENDA_ST` (cancelado com a nota). Reprocesso: `POST /notas-fiscais/{id}/integracao`.
- [x] 2026-12-29 Aviso de pendência (`integracaoErro`) no detalhe da NF-e, com botão Reprocessar, e etiqueta na lista; o aviso lembra que título baixado ou renegociado exige acerto manual.
- [ ] Conferir ao vivo o reprocessamento da pendência da NF-e (e regenerar `fiscal.d.ts` com o serviço no ar).
- [x] 2026-12-28 Financeiro: resumo por faixa de atraso (`GET /api/v1/relatorios/titulos-em-aberto/faixas-atraso`). Tela no web feita (cartões em Títulos em Aberto).
- [x] 2026-12-28 OS: fila com filtros (`empresaId`, `osStatusId`, `colaboradorId`, `abertas`, `atrasadas`). Tela no web feita.
- [x] 2026-12-28 CRM: agenda de atividades (`responsavelId`, `concluida`, `atrasadas`) e reabrir oportunidade (`POST /oportunidades/{id}/reabrir`, gerência). Telas no web feitas (Agenda de Atividades; Reabrir na lista de oportunidades).

## Lacunas de estoque e produção frente ao mercado (2026-12-28)

Em ordem de prioridade.

- [x] EST-22 Desmontagem/fracionamento (Estoque → Desmontagem, `/api/v1/transformacoes`, V17): um produto vira vários no mesmo depósito, custo rateado por quantidade ou percentual, numa transação. Sem estorno (corrigir por ajuste) e sem informar lote/validade; sem teste em navegador. Reiniciar o controle-estoque. Navegador (2026-12-31): registro OK.
- [x] PRD-22 "Onde é usado" (Produção → Fichas técnicas, `GET /api/v1/fichas/onde-usado`): fichas vigentes que consomem o insumo, direta ou via subficha, com consumo por unidade. Sem teste em navegador. Reiniciar o producao-service. Navegador (2026-12-31): OK.
- [x] PRD-23 Coprodutos e subprodutos no apontamento (quantidade e % do custo; V10 produção), com estorno. Sem teste em navegador; Bloco K não os declara. Reiniciar controle-estoque e producao. Navegador (2026-12-31): não exercitado.
- [x] PRD-24 Falta de material antes de liberar (`GET /api/v1/ordens/{id}/disponibilidade`): necessário × saldo livre do depósito de insumos; avisa, não bloqueia. Sem teste em navegador. Reiniciar o producao. Navegador (2026-12-31): OK.
- [x] EST-23 Fechamento de período (Estoque → Configuração, `/api/v1/fechamentos`, V18): até a data fechada não se estorna lançamento nem se aplica inventário aberto nela; movimentos de hoje seguem. Independe do fechamento contábil (manual). Sem teste em navegador. Reiniciar o controle-estoque. Navegador (2026-12-31): só abre; fechar período não acionado.
- [x] EST-24 Consumo interno por centro de custo (Estoque → Consumo interno, `/api/v1/requisicoes-consumo`, V19): solicita, atende (baixa) ou cancela; resumo por centro. Sem estorno (corrigir por ajuste), sem lançamento contábil e sem teste em navegador; a tela exige acesso à contabilidade para listar os centros. Reiniciar o controle-estoque. Navegador (2026-12-31): solicitar, atender e resumo por centro OK; cancelar não.

## Fiscal / Contábil: entregas ao lojista e ao contador, sem SEFAZ (2026-12-28)
- [x] CNT-01 Pacote do contador (`GET /api/v1/contador/pacote`, tela Fiscal > Contador): ZIP com XML das NF-e (autorização e cancelamento), inutilizações, DANFE opcional e índice CSV de NF-e/NFC-e; até 1 ano, 5.000 notas, 500 DANFE. XML de NFC-e/NFS-e/CT-e/MDF-e e CC-e ficam fora (o ERP não os guarda ou falta incluir).
- [x] CNT-02 Numeração com buracos (`GET /api/v1/contador/numeracao`, mesma tela): NF-e/NFC-e do ERP descontando inutilizações homologadas, e números parados em rascunho/enviada/erro/rejeição. NFC-e emitida pelo PDV não entra.
- [x] CNT-03 Validade do certificado (`GET /api/v1/contador/certificado`, card na tela Fiscal > Contador): A1 com alerta 30 dias antes; A3 não é aberto. Só aparece na tela (sem e-mail/notificação).
- [x] CNT-04 Resumo por CFOP/CST (`GET /api/v1/contador/resumo-cfop` + `/pdf` e `/xlsx`, botões na tela Fiscal > Contador): NF-e e NFC-e autorizadas. NFC-e sem CFOP/ST/IPI (o item não os guarda); NFC-e do PDV não entra.
- [x] CNT-05 Lançamentos do período em CSV (`GET /api/v1/lancamentos-contabeis/exportar-csv`, botão "Exportar CSV" em Contabilidade > Lançamentos): uma linha por partida, estornos incluídos, até 1 ano. Layout genérico, sem formato específico de sistema contábil.
- [x] 2026-12-30 Telas de 29–30/12 conferidas em navegador headless (acerto, pendência de NF-e, NF-e cancelada, ruptura e conferência com dados simulados na rota; mobile-bff, agentes e producao fora do ar, só estado de erro). Corrigidas: abas do /m ilegíveis no celular, texto da ruptura, aviso em venda cancelada, estado de erro da chave de IA. Falta ver com os três serviços no ar: custo por modelo com dados, sugestão de preço e tarefas reais.
