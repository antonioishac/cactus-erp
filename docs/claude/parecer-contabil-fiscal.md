# Parecer contábil-fiscal (C02 a C11) — 2027-01-02

Elaborado por assistente de IA fazendo o papel de contador, **não por contador registrado no CRC**. Serve para o
sistema ter um padrão defensável; **não autoriza produção**. A emissão em produção continua travada
(`cactus.fiscal.permitir-producao=false`) e nada foi transmitido. C01 (`cAtivSN`/`gTribSN`) é tratado à parte.

Grau de certeza: **Alto** = texto legal ou oficial claro; **Médio** = fonte oficial lida por resumo, ou só fontes
secundárias concordantes; **Baixo** = interpretação nossa.

## C02 — Venda online: NF-e 55 ou NFC-e 65

**Decisão** (implementada em `PoliticaNfeLoja` + `/api/v1/documentos-venda-online`):

| Operação | Documento | Configurável |
|---|---|---|
| Interestadual | NF-e 55, sempre | não |
| Dentro da UF | NFC-e 65 por padrão | sim: NF-e por empresa, loja e/ou UF |

- NFC-e só admite operação interna (`idDest=1`) — Alto.
- Venda não presencial por NFC-e exige identificar o destinatário com endereço: Ajuste SINIEF 19/16, cláusula quarta,
  VII, "c", com a redação do Ajuste 9/26 (a partir de 03/08/2026) — Médio.
  <https://www.confaz.fazenda.gov.br/legislacao/ajustes/2016/AJ_019_16>
- A UF pode admitir NF-e no lugar da NFC-e (cláusula primeira, § 2º); por isso a NF-e interna é opção, não obrigação — Médio.
- A vedação de NFC-e para CNPJ (Ajuste 11/25) foi revogada pelo Ajuste 12/26 — Médio (mesma página).
- Fontes secundárias citam o Ajuste SINIEF 23/26: NF-e obrigatória quando o comprador puder tomar crédito de ICMS
  (desde 05/10/2026) — Baixo, não lido no CONFAZ. A loja hoje só vende a pessoa física não contribuinte, então não
  alcança; se a loja passar a vender a CNPJ contribuinte, forçar NF-e.
- A flag `CACTUS_FISCAL_LOJA_NFE_INTERESTADUAL` deixou de existir (desligada, permitia documento errado).
- NF-e interestadual da loja: DIFAL em base única (C05); limites: IBGE do município informado na emissão, ICMS-ST
  recusado, sem botão no web.

Os grandes ERPs (TOTVS, Bling, Tiny) deixam o documento configurável por canal/loja com NF-e obrigatória fora da UF;
comparação de conhecimento geral, não verificada nesta rodada.

## C03 — Alíquotas IBS/CBS e cClassTrib

| Ano | IBS UF | IBS Mun | CBS | Fonte | Certeza |
|---|---|---|---|---|---|
| 2026 | 0,10 | 0,00 | 0,90 | LC 214/2025 arts. 343 e 346 | Alto |
| 2027 | 0,05 | 0,05 | 10,40 | LC 214 arts. 344 e 347; Res. Senado 61/2026 (referência 10,5%); Ato Conjunto RFB/CGIBS 29/2026, arts. 2º a 4º (texto oficial lido) | Alto |

- 2027 carregado em `V25__aliquota_ibs_cbs_2027.sql` (ERP) e em `IbsCbsNfce` (PDV). O Ato Conjunto 29/2026, art. 3º, § 1º:
  sem lei específica, CBS = 10,5% − 0,1 = **10,4%**; se vier lei específica, vale a alíquota dela − 0,1.
  <https://cgibs.gov.br/upload/arquivos/202612/29230730-ato-conjunto-rfb-cgibs-29-29-12-dou.pdf>
- Até 28/02/2027 o destaque de IBS/CBS é só teste, sem cobrança (ver "PIS/Cofins em 2027").
- `cClassTrib` padrão: `000001` (tributação integral). Redução e isenção continuam por produto/grupo, pela tabela oficial.
- Simples Nacional: as alíquotas acima não são destacadas por dentro do DAS; ver C01.
- 2028 em diante: sem linha cadastrada; a emissão em produção é recusada (de propósito).

## C04 — Plano de contas e contabilização por evento

Implementado: `POST /api/v1/plano-contas/aplicar-padrao?empresaId=` e botão **Aplicar modelo padrão** na tela Plano
de Contas. Cria só o que falta; conta com o mesmo código e outro nome fica como está e vira aviso; regra existente
não é alterada. Estrutura na linha dos planos simplificados da ITG 1000 (CFC)
<https://cfc.org.br/wp-content/uploads/2023/01/ITG-1000.pdf>; o PDF não foi transcrito, os códigos são nossos — Médio.

| Evento | Débito | Crédito |
|---|---|---|
| Venda (ERP e PDV) | 1.1.2.01 Clientes | 4.1.1.01 Receita de vendas |
| Compra recebida | 1.1.3.01 Estoques | 2.1.1.01 Fornecedores |
| Devolução a fornecedor | 2.1.1.01 | 1.1.3.01 |
| Recebimento de título | Bancos; Descontos concedidos | Clientes; Juros; Multas |
| Pagamento de título | Fornecedores; Juros pagos; Multas pagas | Bancos; Descontos obtidos |
| Repasse de cartão/PIX | Bancos; Taxas de cartão | Clientes |
| Consumo na produção | 1.1.3.02 Em elaboração | 1.1.3.01 Estoques |
| Mão de obra/máquina | 1.1.3.02 | 5.1.2.01 Custos aplicados |
| Produto acabado | 1.1.3.03 Acabados | 1.1.3.02 |

Devolução e cancelamento de venda ajustam ou estornam o lançamento original (já existente).

**Limites que o contador precisa aceitar ou mandar mudar:**

1. **CMV** não é automático (inventário periódico): lançar no fechamento `D 5.1.1.01 C 1.1.3.01` = estoque inicial +
   compras − estoque final.
2. **Venda em dinheiro no PDV** fica em Clientes: não há evento de recebimento em espécie. Transferir por lançamento
   manual `D 1.1.1.01 Caixa C 1.1.2.01` até o evento existir.
3. **Tributos sobre vendas e a recuperar** não são segregados (o evento traz só o total). No Simples, apurar o DAS por
   lançamento mensal; no regime normal isso é obrigatório antes de usar a contabilidade como oficial.
4. Título lançado à mão (despesa sem compra) e pago gera débito em Fornecedores sem crédito anterior: reclassificar
   para a despesa.
5. Banco único (1.1.1.02): não distingue a conta bancária da baixa.

## C05 — DIFAL

**Base única**, DIFAL = base × (alíquota interna do destino − interestadual), FCP à parte, 100% ao destino. Alíquota
interna e FCP são configuração por UF (regra de ICMS / geração do CT-e); nenhuma é presumida. LC 190/2022 e Convênio
ICMS 236/2021, cláusula segunda, para **não contribuinte** — Médio/Alto. Base dupla não foi oferecida como opção:
aplica-se a contribuinte (uso e consumo), operação que o ERP não emite. Simples e MEI não recolhem (STF ADI 5464) — Alto.

## C06 — Base de IBS/CBS do CT-e regime normal

PIS e Cofins não integram a base (LC 214, art. 12, § 2º, V) — Alto. Eles valem **até 28/02/2027** (ver abaixo). O CT-e do
ERP não os calcula: base = prestação − ICMS − DIFAL − FCP, um pouco maior até essa data (período em que o destaque de
IBS/CBS é só teste). A partir de 01/03/2027 não há o que deduzir.

## C07 — Transferência entre filiais

**Decisão padrão:** sem incidência de ICMS (LC 204/2023, ADC 49), com transferência do crédito das operações
anteriores, limitada à alíquota interestadual (Convênio ICMS 109/2024); CFOP 5152/6152 na saída e 1152/2152 na
entrada (5409/6409 com ST). A opção de equiparar a operação tributada é anual e irretratável: só com decisão escrita
do contador. Certeza Médio (fontes secundárias sobre o Convênio; conferir o decreto da UF).
**A NF-e de transferência ainda não é emitida pelo ERP** (EST-19b), então não há configuração a ligar.

## C08 — NF-e de devolução e troca

Mantido o implementado: `finNFe=4`, nota original referenciada, tributos proporcionais, CFOP de entrada
correspondente (5102→1202, 6108→2202, 5405→1411...), emitida pela empresa quando o comprador é não contribuinte;
contribuinte emite a própria. Troca = devolução + nova venda — Médio. Falta devolução a partir de **NFC-e**
(hoje só de NF-e) e a escrituração da devolução no SPED.

## C09 — `pDif` (510001/515001) e `cClassTribReg`

**Continuam sem valor e a emissão continua recusada** (422). Nem a NT 2025.002 nem a tabela oficial fixam um valor
global; o diferimento do art. 138 da LC 214 depende da operação. Padrão mais seguro: não emitir. Só configurar
(`cactus.fiscal.ibs-cbs.*`) com indicação escrita do contador — Alto quanto à cautela.

## C10 — ST, redução de base e crédito do Simples

Fórmulas revisadas no código: ST `base × (1+MVA) × %base × alíquota ST − ICMS próprio`; redução de base sobre
`valor líquido + frete`; `vCredICMSSN = base × pCredSN`. Coerentes com a LC 87/96 e a LC 123/2006 — Médio.
A confirmar: MVA **ajustada** na interestadual deve ser cadastrada já ajustada; FCP-ST não é calculado; PIS/Cofins
por CST do item até 2026.

## C11 — Bloco K

Obrigatório para industriais e equiparados (CNAE 10 a 32) e atacadistas (462 a 469) do regime normal; Simples e MEI
fora (Ajuste SINIEF 2/2009 e alterações; leiaute no Guia Prático da EFD ICMS/IPI) — Médio. Escalonamento por CNAE e
faturamento: para a maioria, só saldos (K200/K280). **Decisão:** não construir agora (cliente-alvo é comércio e
pequeno porte no Simples); construir K200/K280 quando entrar cliente industrial do regime normal.

## PIS/Cofins em 2027: valem até 28/02/2027 (corrigido em 2027-01-02)

A EC 132/2023 (art. 126 do ADCT) e a LC 214 (art. 542) extinguiam PIS e Cofins em 01/01/2027. **Isso mudou**: o acordo
homologado no STF nas ADIs 8.053/8.071 (21/12/2026) adiou CBS, IBS e IS para **01/03/2027** e manteve PIS/Cofins até
28/02/2027 "no mesmo regime jurídico". Comunicado conjunto RFB/CGIBS (publicado em 23/12/2026) — Alto:
<https://www.gov.br/fazenda/pt-br/canais_atendimento/imprensa/notas-conjuntas/comite-gestor-do-IBS-e-receita-federal-emitem-comunicado-conjunto-sobre-adiamento-da-reforma-tributaria>.
O acordo está **sujeito a referendo do Plenário do STF**: acompanhar.

- NT 2025.002-RTC v1.62 (dez/2026): o grupo PIS/COFINS deixou de ser exigido na NF-e com emissão em 2027 (Q01-20 e
  S01-20, exceção 2), e o destaque de IBS/CBS até 28/02 aceita as alíquotas de 2026 ou 2027.
  <https://www.nfe.fazenda.gov.br/portal/exibirArquivo.aspx?conteudo=jSbrC2dPO8M%3D>
- **Implementado**, pela data de emissão: até 28/02/2027 nada muda (calcula e deduz da base de IBS/CBS); de 01/03 em
  diante a NF-e, a NFC-e da loja e a NFC-e do PDV não calculam, não deduzem e não levam os grupos PIS/COFINS (totais
  0,00). Devolução de nota anterior repete o que a origem destacou — Baixo (interpretação nossa).
- Se o Plenário derrubar o acordo: `CACTUS_FISCAL_FIM_PIS_COFINS` e `CACTUS_PDV_FIM_PIS_COFINS` (padrão `2027-03-01`).
- SPED Contribuições de janeiro e fevereiro de 2027 continua obrigatório (mesmo comunicado).
- Aberto: a NFC-e da loja vai por INI do ACBr; a omissão das seções PIS/COFINS não foi conferida no ACBr. Conferir
  também se IBS/CBS entram na base do ICMS na UF (controvérsia aberta).

## O que o contador responsável precisa assinar antes de produção

1. Tabela de documento por operação (C02) e se algum cliente vende online a CNPJ contribuinte.
2. Inexistência de lei específica com CBS diferente da do Ato Conjunto 29/2026, e o referendo do acordo no STF.
3. Plano de contas, regras e os cinco limites de C04.
4. Alíquota interna e FCP de cada UF de destino (C05).
5. Opção de transferência de mercadoria (C07) antes de qualquer NF-e de transferência.
6. Tributação por grupo de produto, incluindo PIS/Cofins até 28/02/2027, ST/MVA e `pCredSN`.
7. Manter recusados `pDif` e `cClassTribReg`, ou informar os valores por escrito (C09).
8. Enquadramento no Bloco K de cada cliente (C11).
