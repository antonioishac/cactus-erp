# Instalar o Cactus ERP num servidor

## O que precisa
- Linux com Docker e o plugin Compose.
- Cerca de 8 GB de RAM livres (13 serviços Java, MySQL e RabbitMQ; cada serviço limitado a 384 MB em `CACTUS_JAVA_OPTS`).
- Portas 80, 443, 3000 (vitrine da loja) e 8081 a 8094 (APIs) liberadas para quem vai usar.

## Primeira subida
```bash
cd deploy
./gerar-env.sh erp.suaempresa.com.br voce@suaempresa.com.br   # domínio público: certificado automático
# ou, em rede local, por IP ou nome interno (certificado próprio):
./gerar-env.sh 192.168.0.10
docker compose up -d --build
```
Acesse `https://<endereço>`, usuário `admin`, senha em `CACTUS_ADMIN_SENHA_INICIAL` no `.env`. O sistema pede para trocar essa senha no primeiro acesso.

Com certificado próprio (`internal`), cada computador precisa confiar na autoridade do Caddy, senão o login falha
(o navegador não deixa o site chamar as APIs com certificado desconhecido):
```bash
docker compose cp proxy:/data/caddy/pki/authorities/local/root.crt ./cactus-raiz.crt
```
Importe `cactus-raiz.crt` como autoridade raiz confiável em cada máquina. O PDV é Java e **não** usa a loja de
certificados do Windows: em cada caixa, importe também no Java dele (senha padrão `changeit`), ou use um domínio
público, que dispensa tudo isto.
```bash
keytool -importcert -cacerts -alias cactus-erp -file cactus-raiz.crt
```

## Ligar um caixa (PDV)
Crie a credencial da loja em **Sincronização PDV > Clientes de loja** e configure no computador do caixa:
```
CACTUS_SYNC_HABILITADO=true
CACTUS_SYNC_ERP_URL=https://<endereço>:8087
CACTUS_SYNC_TOKEN_URL=https://<endereço>:8082/oauth2/token
CACTUS_SYNC_LOJA_ID=<id da loja>
CACTUS_SYNC_CLIENT_ID=<da credencial>
CACTUS_SYNC_CLIENT_SECRET=<da credencial>
```
As demais variáveis (`CACTUS_SYNC_DISPOSITIVO_ID`, depósito etc.) estão no `application.properties` do PDV.

## Atualizar
```bash
./backup.sh /backups/cactus && git pull && docker compose up -d --build
```
As migrations rodam sozinhas na subida de cada serviço.

## Backup
`./backup.sh <pasta>` copia os bancos, os documentos do GED e as imagens da loja e apaga as cópias com mais de 14 dias
(`MANTER_DIAS=30 ./backup.sh <pasta>` muda o prazo; `0` guarda tudo). Para agendar todo dia às 2h:
`./agendar-backup.sh /backups/cactus` (use `./agendar-backup.sh <pasta> 4` para outra hora; o log fica em `<pasta>/backup.log`).
Guarde as cópias fora do servidor, junto com `deploy/.env` e `deploy/segredos/`.

Para voltar a uma cópia (substitui os dados atuais e pede confirmação):
```bash
./restaurar.sh /backups/cactus 20261215-001312
```
Em servidor novo, traga antes o `deploy/.env` e o `deploy/segredos/` originais. As filas do RabbitMQ não entram na cópia.

## O que ainda depende de contratação ou decisão
- Pagamento online, frete e e-mail: a loja sobe com os provedores **simulados** (nenhum dinheiro é cobrado e nenhum
  e-mail sai).
- Documentos fiscais: emissão em **homologação**; produção exige certificado A1 e `CACTUS_FISCAL_PERMITIR_PRODUCAO`.
- Mudou o endereço do servidor: altere `CACTUS_HOST` no `.env` e rode `docker compose up -d --build`.
