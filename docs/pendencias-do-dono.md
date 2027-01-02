# O que depende de você, do contador e de equipamentos

Mapa tirado do `BACKLOG.md` em 2027-01-02. Nada aqui é resolvido só com programação.
Prioridade: **A** trava vender ou tem prazo, **M** trava um recurso, **B** pode esperar.

## 1. Depende de você (decisões, acessos e contas)

| # | Pri. | O que fazer | Libera |
|---|---|---|---|
| V01 | A | Rodar `tools/homologacao/subir-fiscal-a1.ps1` (digitar a senha do certificado) | Teste de CT-e e MDF-e em homologação |
| V02 | A | Informar certificado (e CSC, na loja) conforme `cactus-pdv/CERTIFICADO_NFCE.md` | Teste de NFC-e no PDV e na loja |
| V03 | A | Definir o certificado de produção de cada cliente e o credenciamento na SEFAZ. O certificado de teste atual é só homologação | Emitir nota com valor fiscal |
| V04 | A | Reempacotar o PDV e ligar a sincronização no banco real (backup antes) | Correções do PDV no caixa |
| V05 | A | Servidor Linux com domínio público | Instalação, HTTPS, backup agendado |
| V06 | M | Autorizar (ou executar) a criação dos bancos `producao`, `agentes` e `mobile` com o root do MySQL | Produção/MRP, IA e mobile rodando na sua máquina |
| V07 | M | Conta Mercado Pago (sandbox e depois produção) | PIX, boleto e cartão reais |
| V08 | M | Conta Melhor Envio (sandbox) | Frete real e etiqueta |
| V09 | M | SMTP/SES e modelos de WhatsApp | E-mails da loja, pedido ao fornecedor, cobrança |
| V10 | M | Projeto Firebase | Notificações do app |
| V11 | M | Contas Google Play e Apple Developer; um Mac ou serviço de build | Publicar o app de delivery |
| V12 | B | Credenciamento voluntário e RNTRC real da transportadora; CIOT, seguradora e apólice | MDF-e completo |
| V13 | B | Decidir 14 saldos com custo médio distorcido (`tools/consultas/custo_medio_distorcido.sql`) e conferir comissões das vendas com valor bruto (`tools/consultas/vendas_pdv_item_bruto.sql`) | Relatórios corretos |
| V14 | B | Revogar o CSC colado no chat, remover o certificado instalado no Windows e apagar `C:\popup-shots`, `C:\telas-pdv`, `C:\telas-reais`, `C:\pdv-logs-teste`, `C:\tmp_nope` | Higiene de segurança |

## 2. Depende do contador

| # | Pri. | Pergunta |
|---|---|---|
| C01 | A | `cAtivSN`/`gTribSN` na NF-e e NFC-e do Simples: o prazo de 01/03/2027 está confirmado? Qual o código de atividade e as alíquotas? |
| C02 | A | Venda online: emite NFC-e ou NF-e? Validar a NF-e interestadual da loja |
| C03 | A | Alíquotas efetivas de IBS/CBS do Simples (NF-e, CT-e) e o `cClassTrib` |
| C04 | A | Regras de contabilização por evento (venda, compra, devolução, baixa): quais contas? Sem isso os lançamentos ficam pendentes |
| C05 | M | DIFAL por UF: base única ou dupla; alíquota interna e FCP |
| C06 | M | CT-e regime normal: deduzir PIS/COFINS da base de IBS/CBS? |
| C07 | M | NF-e de transferência entre filiais: destaca ICMS ou só transfere crédito (ADC 49 / LC 204/2023)? CFOPs |
| C08 | M | NF-e de devolução e de troca da loja |
| C09 | M | `pDif` de 510001/515001 e `cClassTribReg` dos 550xxx/200022/200024 |
| C10 | M | Fórmulas de ST, redução de base e crédito do Simples já programadas: validar |
| C11 | B | Bloco K do SPED: é obrigatório para o cliente-alvo? Leiaute |

## 3. Depende de equipamento

| # | Pri. | Equipamento | Conferir |
|---|---|---|---|
| E01 | A | Impressora térmica | DANFE NFC-e com QR, cupom, nome do vendedor |
| E02 | A | Terminal de caixa real com gaveta e leitor | Fluxo completo de venda |
| E03 | M | Impressora de cozinha/bar | Comanda de produção e cancelamento |
| E04 | M | Impressora de etiquetas A4 e bobina, e leitor | Etiquetas de produto, lote e endereço |
| E05 | M | Coletor ou celular com câmera | Contagem, separação e uso sem rede |
| E06 | B | Celulares Android e iPhone | App de delivery |
| E07 | B | Token A3 (somente o titular digita o PIN) | Emissão com A3 |

## 4. Depende de outras pessoas

| # | O que |
|---|---|
| O01 | Jurídico/LGPD: base legal para copiar o comprador da loja para o CRM |
| O02 | Responsável técnico de alimentos: %VD, lupa "alto em", alergênicos e leiaute da tabela (se vender para indústria de alimentos) |
| O03 | Uma NF-e emitida por outra empresa para a empresa de teste, para validar a manifestação do destinatário |
| O04 | Uma empresa do regime normal (CRT 3) para validar IBS/CBS na SEFAZ |
