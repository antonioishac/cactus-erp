# Certificado A1 e NFC-e no terminal do PDV

Passo a passo para quando o certificado digital chegar. O certificado e as senhas **nunca** vão para o banco, para o
`application.properties` nem para o git: ficam só no terminal, por variável de ambiente.

## O que você precisa
- Certificado **A1** (arquivo `.pfx`/`.p12`) do CNPJ da loja. A3 (token/cartão) não é suportado.
- A inscrição estadual e o regime (CRT) da loja preenchidos na **Empresa** do ERP — eles chegam ao PDV pela sincronização
  (`LOJA_CONFIGURACAO`). Conferir em Sincronização PDV após o primeiro pull.
- O CSC não é usado (a NFC-e do PDV sai pelo fluxo sem ele).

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

## 3. Homologação primeiro
1. No `PDV_CONFIGURACAO` do caixa: `NFCE_HABILITADA='S'`, `NFCE_AMBIENTE='2'` (homologação) e a **série** do terminal
   (`NFCE_SERIE`; cada terminal tem a sua).
2. Fazer uma venda de teste e conferir `STATUS_FISCAL` da venda (`P` pendente, `E` emitida, `N` não emitida).
3. Se falhar antes de assinar (certificado, cadastro, série), o reprocessamento automático tenta de novo a cada 5 minutos
   depois da correção.

## 4. Produção
Só depois de homologar: `NFCE_AMBIENTE='1'` **e** `CACTUS_PDV_FISCAL_PERMITIRPRODUCAO=true`. Sem a variável, o terminal
em produção não emite (trava de segurança contra virar produção por engano).

## Como o suporte confere
O pacote de diagnóstico (F8 na tela de sincronização) traz em `info.txt` se o certificado e as cadeias estão
configuradas e se a produção está liberada — sem caminho de arquivo nem senha.
