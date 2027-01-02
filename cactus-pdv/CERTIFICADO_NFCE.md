# Certificado A1 e NFC-e no terminal do PDV

Passo a passo para quando o certificado digital chegar. O certificado e as senhas **nunca** vão para o banco, para o
`application.properties` nem para o git: ficam só no terminal, por variável de ambiente.

## O que você precisa
- Certificado **A1** (arquivo `.pfx`/`.p12`) do CNPJ da loja. A3 (token/cartão) não é suportado.
- A inscrição estadual e o regime (CRT) da loja preenchidos na **Empresa** do ERP — eles chegam ao PDV pela sincronização
  (`LOJA_CONFIGURACAO`). Conferir em Sincronização PDV após o primeiro pull.
- **CSC: o PDV não usa e não há onde informar.** O QR Code é o da versão 3 (NT 2025.001), sem CSC: a emissão normal
  leva só a chave e a contingência é assinada com o certificado. Em São Paulo o CSC só é necessário na **Loja Virtual**
  (NFC-e do `fiscal-service`), ver a seção "CSC (Loja Virtual)" no fim.

## 1. Cadeia TLS dos autorizadores (uma vez, por quem opera)
Os autorizadores da SEFAZ usam ICP-Brasil, que não está no truststore do Java. Gere um keystore por ambiente com a
mesma biblioteca do `fiscal-service` e **confira os fingerprints** antes de distribuir:

```
java -cp fiscal-service.jar -Dloader.main=br.com.cactusdigital.erp.fiscal.sefaz.GeradorCadeiaCertificados ^
     org.springframework.boot.loader.launch.PropertiesLauncher HOMOLOGACAO C:\cactus\certificado\homologacao.cacerts SENHA
java ... PRODUCAO C:\cactus\certificado\producao.cacerts SENHA
```

## 2. Variáveis de ambiente no terminal (Windows)
```
CACTUS_PDV_FISCAL_CERTIFICADO_ARQUIVO=C:\cactus\certificado\loja.pfx
CACTUS_PDV_FISCAL_CERTIFICADO_SENHA=<senha do certificado>
CACTUS_PDV_FISCAL_CADEIACERTIFICADOS_HOMOLOGACAO_ARQUIVO=C:\cactus\certificado\homologacao.cacerts
CACTUS_PDV_FISCAL_CADEIACERTIFICADOS_HOMOLOGACAO_SENHA=<senha do keystore>
CACTUS_PDV_FISCAL_CADEIACERTIFICADOS_PRODUCAO_ARQUIVO=C:\cactus\certificado\producao.cacerts
CACTUS_PDV_FISCAL_CADEIACERTIFICADOS_PRODUCAO_SENHA=<senha do keystore>
CACTUS_PDV_FISCAL_RESPONSAVELTECNICO_CNPJ=<CNPJ da software house>
CACTUS_PDV_FISCAL_RESPONSAVELTECNICO_CONTATO=<nome>
CACTUS_PDV_FISCAL_RESPONSAVELTECNICO_EMAIL=<e-mail>
CACTUS_PDV_FISCAL_RESPONSAVELTECNICO_TELEFONE=<telefone>
```
`infRespTec` é exigido por várias UFs (rejeição 972 quando ausente).

### Sem gravar a senha (recomendado)
Não use `setx` nem variável de sistema para as senhas (ficariam gravadas no registro do Windows). Use o script, que
pede as senhas sem eco, mantém só na memória do processo e apaga ao fechar o PDV:
```
powershell -ExecutionPolicy Bypass -File executar-pdv-nfce.ps1 -Certificado C:\cactus\certificado\loja.pfx
```
As variáveis que não são segredo (`CACTUS_PDV_FISCAL_RESPONSAVELTECNICO_*`) podem ficar fixas no Windows.

## 3. Homologação primeiro
1. No `PDV_CONFIGURACAO` do caixa: `NFCE_HABILITADA='S'`, `NFCE_AMBIENTE='2'` (homologação) e a **série** do terminal
   (`NFCE_SERIE`; cada terminal tem a sua).
2. Fazer uma venda de teste e conferir `STATUS_FISCAL` da venda (`P` pendente, `E` emitida, `N` não emitida).
3. Se falhar antes de assinar (certificado, cadastro, série), o reprocessamento automático tenta de novo a cada 5 minutos
   depois da correção.

## Teste automático em homologação (sem tela)
Um comando, na raiz do repositório: venda, autorizar, DANFE, cancelar e inutilizar no banco de teste `cactus_pdv_e2e`,
com os dados de `tools/homologacao/seed.env`. A senha é pedida na hora e a produção fica travada:
```
.\tools\homologacao\testar-nfce-pdv.ps1 -Certificado "C:\caminho\certificado.pfx"
```
`-Simular` roda o mesmo roteiro com certificado autoassinado, sem transmitir. Evidências em
`%USERPROFILE%\.cactus\homologacao` (XML e DANFE, com dados da empresa, ficam em `privado\`). Em SP, BA e AC a
inutilização não existe mais (Ajuste SINIEF 38/2026): uma recusa nesse passo sai como `NAO_SE_APLICA_NA_UF`.

## 4. Produção
Só depois de homologar: `NFCE_AMBIENTE='1'` **e** `CACTUS_PDV_FISCAL_PERMITIRPRODUCAO=true`. Sem a variável, o terminal
em produção não emite (trava de segurança contra virar produção por engano).

## Como o suporte confere
O pacote de diagnóstico (F8 na tela de sincronização) traz em `info.txt` se o certificado e as cadeias estão
configuradas e se a produção está liberada — sem caminho de arquivo nem senha.

## O que sai impresso (DANFE NFC-e)
Venda com NFC-e autorizada imprime o DANFE NFC-e com QR Code na impressora do cupom; em contingência saem **duas vias**
("Via Consumidor" e "Via Estabelecimento"), marcadas "Pendente de autorização". Sem documento fiscal, continua o cupom
não fiscal. A 2ª via (menu) segue a mesma regra. Ainda sem impressora física testada: conferir o QR com o celular.
Falta o valor aproximado dos tributos (Lei 12.741/2012): o PDV não tem a tabela IBPT.

## Cancelamento
Consulta de cupom > cancelar: só no turno aberto, com gerente, justificativa de 15 a 255 caracteres e dentro de 30
minutos (`cactus.pdv.fiscal.prazo-cancelamento-nfce-minutos`). Se a resposta de um cancelamento se perder, repetir: o
PDV confirma pela consulta da chave.

## CSC (Loja Virtual)
O CSC de homologação é obtido no portal da SEFAZ-SP (área da NFC-e do contribuinte, ambiente de homologação). Informar:
1. ERP web, **Cadastro Base > Empresas > configuração fiscal**: campos `CSC` e `Id do CSC` (usados no DANFCE em PDF);
2. **ACBrMonitor** (quem assina e transmite a NFC-e da loja): certificado, `CSC`, `Id do CSC` e UF SP, ambiente
   Homologação, na tela do próprio programa. O certificado e a senha ficam no ACBr, nunca no ERP nem no git.
