# TEF do Cactus PDV — estado, gaps e decisões (2026-12-13)

## 1. Auditoria (antes desta entrega)

| Item do ciclo TEF | Estado anterior |
|---|---|
| Cliente TEF | `TefHiperlinkClient`: POST HTTP com contrato inventado (`aprovada/nsu/rede`), **não chamado por nenhuma tela**; sem abstração |
| Pedido de pagamento / aprovação / negativa / timeout | só `ResultadoTef` booleano; timeout = "falha" (perigoso: o host pode ter aprovado) |
| Confirmação (CNF) / desfazimento (NCN) | **inexistente** |
| Comprovantes (via loja/cliente) e reimpressão | inexistente (`ImpressaoService` só imprimia o cupom) |
| Cancelamento de venda TEF (CNC) | inexistente (`CancelamentoVendaService` ignorava cartão) |
| Crash com transação pendente | inexistente (nada persistido antes de falar com o TEF) |
| Idempotência/reentrada | inexistente |
| Persistência NSU/autorização/bandeira/rede/parcelas | `PDV_TOTAL_TIPO_PAGAMENTO` só tinha NSU, REDE(10), CARTAO_DC, ESTORNO; `VendaService` gravava null; **a tela nunca preenchia** |
| Fechamento por tipo | `ConferenciaCaixaService` já totaliza por forma (vale p/ cartão); sem conciliação por NSU |
| Sync para o ERP | `MontadorPayloadErp` enviava nsu/rede/cartaoDc/estornado (sempre vazios); sem autorização/bandeira/parcelas |
| Config | `TEF_HIPERLINK_URL` no banco; flags `TEF`/`TEF_TIPO_GP` em `PDV_TIPO_PAGAMENTO` (sincronizadas do ERP) |

## 2. O que foi implementado

- **Abstração** `service/tef/ClienteTef` (efetuar, confirmar, desfazer, cancelar, consultar por referência).
  - `ClienteTefSimulado`: determinístico, estado em memória, cenários pelos centavos (.01 negada, .02 timeout com host aprovando, .03 erro sem registro, .04 cancelamento recusado, .05 primeiro CNF falha).
  - `TefHiperlinkClient` (reescrito): HTTP sobre o **contrato proposto** (ver javadoc); token só por `CACTUS_PDV_TEF_TOKEN`.
  - `ClienteTefProvider`: `cactus.pdv.tef.modo` = `desligado` (padrão: cartão/PIX é **recusado**, nunca aprovado), `simulado`, `hiperlink`.
- **Máquina de estados persistida** `PDV_TEF_TRANSACAO` (migration `V3__tef_transacao.sql` (Flyway; antes `sql/2026-12-13_tef_transacao.sql`)): INICIADA → APROVADA | NEGADA | INCERTA; INCERTA → DESFEITA | NEGADA; APROVADA → CONFIRMADA | DESFEITA; CONFIRMADA → CANCELADA. Transição inválida lança. Cada mudança é gravada em transação própria (`TefTransacaoGravador`, REQUIRES_NEW), **antes e depois** de falar com o TEF.
- **`TefTransacaoService`**: autorizar (idempotente por cupom+sequência; referência `T<cupom>-<seq>-<tentativa>`), confirmar (CNF), desfazer (NCN), cancelar (CNC, idempotente), resolver incertas (consulta o host; se aprovou, desfaz). Aprovação sem NSU é tratada como incerta.
- **`VendaTefOrquestrador`** (plugado em `EncerramentoVendaController`): nunca finaliza sem todas aprovadas; negada/incerta desfaz as anteriores; falha em `finalizarVenda` desfaz todas; CNF só depois da venda gravada; valor TEF > total é recusado (não há troco em TEF).
- **`TefPendenciaService`**: na subida (`ApplicationReadyEvent`) e a cada 60 s (carência 120 s p/ não colidir com venda em andamento). APROVADA: cupom `F` com pagamento ligado à transação → CNF; senão → NCN. INICIADA/INCERTA → consulta o host.
- **Comprovantes**: `TefComprovanteService` imprime via loja + cliente (texto íntegro do TEF) após o CNF, reimpressão marcada "REIMPRESSAO", comprovante de cancelamento. `ImpressaoService.imprimirBytes` novo.
- **Cancelamento de venda**: `CancelamentoVendaService` cancela no TEF **antes** do cancelamento fiscal (a recusa da adquirente é o erro provável e o fiscal é irreversível); idempotente se a SEFAZ falhar depois.
- **Persistência/sync**: `PDV_TOTAL_TIPO_PAGAMENTO` + `ID_PDV_TEF_TRANSACAO`, `AUTORIZACAO`, `BANDEIRA`, `PARCELAS`, `REDE(30)`; `MontadorPayloadErp` envia `autorizacao`, `bandeira`, `parcelas`, `tefTransacaoId` (campos novos, aditivos).

## 3. Matriz de gaps

| Item | Situação |
|---|---|
| Máquina de estados, CNF/NCN/CNC, idempotência, recuperação pós-crash, orquestração da venda, regras "nunca confirmar sem aprovação / nunca deixar aprovada sem CNF-NCN" | **Feito, verificado por teste unitário contra o simulador** (30 testes) |
| Comprovantes: montagem das vias / reimpressão (lógica) | Feito (lógica testada indiretamente); **impressão física não testada** |
| Persistência JPA (entidade, converters, DDL, FK, REQUIRES_NEW) | Feito, **não testado contra MySQL** (não mexi em banco; migration não aplicada). Compila; mapeamento só valida ao subir |
| Tela: parcelas do crédito (`TefParcelasDialog` + `TefParcelamentoPolicy`, `cactus.pdv.tef.parcelas.maximo`=12 / `.valor-minimo`=5.00; revalidado no `VendaTefOrquestrador`), progresso fora da thread de UI (`TefProgressoDialog`/`TefProgressoModel`, timeout visível, cancelar = pedido honrado entre etapas com NCN das aprovadas), reimpressão do último/da lista do dia e alerta de pendências com "Resolver agora" (Ctrl+T e banner no `Pdv4`; `TefOperacoesController`) | **Feito; lógica testada (`TefTelaLogicaTest`, 10 casos); telas JavaFX NÃO verificadas visualmente** (nunca abertas). Limites: o contrato `ClienteTef` só tem nº de parcelas (sem parcelado loja x emissor); não há como abortar o PIN pad no meio de uma chamada (cancelar só vale entre etapas); mensagens do PIN pad real dependem de callback do provedor (a tela mostra as etapas do PDV). Falta: seleção de forma TEF específica (hoje a forma vem do cadastro `TEF='S'`) |
| Estorno parcial / devolução com cartão (`DevolucaoService` ignora TEF) | **Falta** (CNC hoje é total, só no cancelamento de venda) |
| `PDV_TOTAL_TIPO_PAGAMENTO.ESTORNO='S'` ao cancelar TEF | **Feito** (`TefEstornoMarcador`, chamado em `CancelamentoVendaService` após o CNC; testado com mock). O `HASH_REGISTRO` NÃO é recalculado (o hash do pagamento inclui `ESTORNO`, então o hash gravado na finalização fica divergente do recalculado; nada no PDV verifica esse hash hoje). Inclusão dos campos TEF no hash: **Falta**, de propósito |
| Fechamento: conferência de cartão por NSU/lote vs. relatório da adquirente | **Falta** (totaliza por forma, já existia) |
| Integração real com adquirente (SiTef/PayGo/Hiperlink/APIs diretas) | **Depende de homologação com o provedor + certificação + PIN pad real.** O `TefHiperlinkClient` implementa um contrato *proposto*; o kit oficial (CliSiTef.dll / PayGo) é DLL nativa, exigindo adaptador JNA ou gateway local. Nada disso foi exercitado |
| Campos reais do protocolo (cód. de retorno, tabela de erros, modo PIX/QR, PIN pad, pendência nativa `ConsultaPendencia`) | Depende do provedor |
| Certificação PCI/regras de impressão da adquirente (conteúdo exato das vias, texto obrigatório) | Depende do provedor |

## 4. Decisões

1. TEF desligado por padrão e **falha fechado**: sem TEF habilitado, forma de cartão/PIX não vende.
2. Timeout/erro **nunca** é "negada" antes de consultar o host; vira INCERTA e é desfeita.
3. A venda é a fonte da verdade para decidir CNF x NCN na recuperação (cupom `F` + pagamento ligado à transação).
4. Estados gravados em REQUIRES_NEW para não regredirem se uma transação externa der rollback.
5. Cancelamento TEF antes do fiscal; ambos idempotentes.
6. Modo `simulado` existe no código de produção, mas só ativa por configuração explícita e loga aviso; nunca é padrão.
7. Segredos só por variável de ambiente: `CACTUS_PDV_TEF_MODO`, `CACTUS_PDV_TEF_URL`, `CACTUS_PDV_TEF_TOKEN`.

## 5. Contrato com o ERP (implementado no ERP em 2026-12-13: `vendas-service` V8 + `financeiro-service` V10; texto abaixo é a proposta original)

Hoje o ERP recebe os pagamentos no payload de venda (`pagamentos[]`). Campos novos enviados pelo PDV por pagamento:
`nsu`, `rede` (adquirente), `cartaoDebitoCredito`, `autorizacao`, `bandeira`, `parcelas`, `tefTransacaoId` (id local), `estornado`.

Para o item "Recebíveis de cartão/PIX" do BACKLOG, o ERP deve:
- aceitar esses campos (DTO tolerante a campos novos) e gerar **recebível** por pagamento TEF: valor, data da venda, adquirente (`rede`), bandeira, NSU, autorização, parcelas (um título por parcela, vencimento = D+prazo da adquirente/bandeira, taxa MDR vinda do cadastro);
- tratar `estornado=true`/venda cancelada como estorno do recebível (idempotente por `loja + dispositivo + tefTransacaoId`);
- chave de idempotência sugerida: `(dispositivoId, tefTransacaoId)` ou `(adquirente, nsuHost, autorizacao)`;
- evento opcional futuro `PDV_TEF_TRANSACAO` (situação, NSU, valor) para auditoria de pendências/desfeitas na retaguarda.

## 6. Como ativar para teste (simulador)

1. Subir o PDV no schema de **desenvolvimento**: o Flyway aplica a V3 (`V3__tef_transacao.sql`).
2. `CACTUS_PDV_TEF_MODO=simulado`; marcar a forma de pagamento com `TEF='S'` e `CODIGO_PAGAMENTO_NFCE` 03 (crédito), 04 (débito) ou 17 (PIX).
3. Testes: `mvnw test -Dtest='Tef*Test'` (30 casos, sem banco).
