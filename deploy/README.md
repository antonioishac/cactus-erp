# Instalar o Cactus ERP num servidor

## O que precisa
- Linux com Docker e o plugin Compose.
- Cerca de 8 GB de RAM livres (13 serviços Java, MySQL e RabbitMQ; cada serviço limitado a 384 MB em `CACTUS_JAVA_OPTS`).
- Portas 80, 443, 3000 (vitrine da loja) e 8081 a 8097 (APIs) liberadas para quem vai usar.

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

## Homologação no Docker local (Windows)
A instalação completa na própria máquina, sem nada exposto à rede: projeto `cactus-homolog`, volumes e MySQL próprios (não usa o
`cactus-mysql` de desenvolvimento), portas só em `127.0.0.1` com o prefixo `1` (a stack de desenvolvimento continua em 80xx).
O `docker-compose.homolog.yml` limita a memória e manda todo e-mail para o Mailpit (nada sai de verdade).

| O quê | Endereço |
|---|---|
| ERP | https://localhost:18443 |
| Loja (vitrine) | https://localhost:13000 |
| E-mails enviados (Mailpit) | http://localhost:18025 |
| APIs | https://localhost:18081 a 18097 |

Usuário `admin`, senha em `CACTUS_ADMIN_SENHA_INICIAL` no `deploy/.env` (o sistema pede a troca no primeiro acesso).
**Uma vez só**, confie no certificado local, senão o login falha (feche e abra o navegador depois):
```powershell
cd deploy
docker compose cp proxy:/data/caddy/pki/authorities/local/root.crt ./cactus-raiz.crt
certutil -user -addstore Root cactus-raiz.crt
```

Dia a dia, dentro de `deploy/` (o `.env` já aponta o projeto e os arquivos do compose):
```bash
docker compose up -d          # abre; os 17 serviços sobem juntos e levam alguns minutos (até lá, erro 502)
docker compose ps             # situação
docker compose stop           # para e libera a memória; os dados ficam
docker compose up -d --build  # atualiza depois de um git pull
./backup.sh /c/Projetos/cactus-homolog-backups                      # Git Bash
./restaurar.sh /c/Projetos/cactus-homolog-backups AAAAMMDD-HHMMSS   # Git Bash
```
`docker compose down -v` **apaga os dados** da homologação. Ligada, ela usa cerca de 6,5 GB de RAM: pare quando não estiver usando.
O primeiro `--build` compila tudo e leva dezenas de minutos; com pouca memória, construa um serviço por vez
(`docker compose build seguranca-service`, depois os demais).

Para recriar do zero em outra máquina (Git Bash): `./gerar-env.sh localhost` e acrescente ao `.env`:
```
COMPOSE_PROJECT_NAME=cactus-homolog
COMPOSE_FILE=docker-compose.yml;docker-compose.homolog.yml
COMPOSE_PATH_SEPARATOR=;
CACTUS_PREFIXO=1
CACTUS_JAVA_OPTS=-Xms32m -Xmx192m -Xss512k -XX:+UseSerialGC -XX:TieredStopAtLevel=1
CACTUS_DB_POOL=3
```
No primeiro start de um banco vazio o BI pode registrar um erro de tabela inexistente (subiu antes de a loja criar as tabelas); a carga seguinte corrige.

## Atualizar
```bash
./backup.sh /backups/cactus && git pull && docker compose up -d --build
```
As migrations rodam sozinhas na subida de cada serviço.

## Backup
`./backup.sh <pasta>` copia os bancos, os documentos do GED, as imagens da loja e as fotos de produto e apaga as cópias com mais de 14 dias
(`MANTER_DIAS=30 ./backup.sh <pasta>` muda o prazo; `0` guarda tudo). Para agendar todo dia às 2h:
`./agendar-backup.sh /backups/cactus` (use `./agendar-backup.sh <pasta> 4` para outra hora; o log fica em `<pasta>/backup.log`).
Guarde as cópias fora do servidor, junto com `deploy/.env` e `deploy/segredos/`.

Para voltar a uma cópia (substitui os dados atuais e pede confirmação):
```bash
./restaurar.sh /backups/cactus 20261215-001312
```
Em servidor novo, traga antes o `deploy/.env` e o `deploy/segredos/` originais. As filas do RabbitMQ não entram na cópia.

## Ajustes opcionais da loja virtual

Variáveis de ambiente do `loja-virtual-service` (nome do `application.yml` em maiúsculas, `.` e `-` viram `_`); acrescente em `environment:` do serviço no `docker-compose.yml` só se quiser mudar o padrão:

| Variável | Padrão | Efeito |
|---|---|---|
| `CACTUS_LOJA_PLANO_LIMITE_PRODUTOS_BASICO` / `_INTERMEDIARIO` / `_PREMIUM` | 200 / 2000 / 0 | produtos por plano (0 = sem limite) |
| `CACTUS_LOJA_MENSALIDADE_VALOR_BASICO` / `_INTERMEDIARIO` / `_PREMIUM` | 99 / 199 / 399 | mensalidade por plano (valores a confirmar com o comercial) |
| `CACTUS_LOJA_MENSALIDADE_DIA_VENCIMENTO` | 10 | dia do vencimento |
| `CACTUS_LOJA_MENSALIDADE_INADIMPLENCIA_DIAS` | 0 | dias de atraso até suspender a loja sozinho (0 = nunca; suspensa, a vitrine sai do ar) |
| `CACTUS_LOJA_DEVOLUCAO_VALE_VALIDADE_DIAS` | 90 | validade do vale-troca |

### Pagamento e importação de fotos da loja (exigem configuração)

- **`CACTUS_LOJA_PAGAMENTO_GATEWAY`** (sem padrão no compose; hoje o único gateway real implementado é `MERCADO_PAGO`): aponte para um gateway real. O padrão do código é `SIMULADOR`, que aprova qualquer cobrança e **só sobe nos profiles `dev` e `test`**: em `prod` o `loja-virtual-service` recusa iniciar com ele. Em branco, o serviço sobe mas o checkout não consegue cobrar (erro "gateway não encontrado") até a variável ser definida. Para `MERCADO_PAGO` também é preciso `cactus.loja.pagamento.mercado-pago.*` (`enabled=true`, `access-token`, `webhook-secret`), por variável de ambiente `CACTUS_LOJA_PAGAMENTO_MERCADO_PAGO_*`, incluídas no `environment:` do serviço.
- **`CACTUS_LOJA_IMPORTACAO_HOSTS_IMAGEM_PERMITIDOS`** (propriedade `cactus.loja.importacao.hosts-imagem-permitidos`): lista de hosts, separados por vírgula, de onde a importação pode baixar fotos. Em `prod` é obrigatória para baixar qualquer foto; vazia, a importação segue sem fotos externas.
- **`CACTUS_AGENTES_IMAGEM_HOSTS_PERMITIDOS`** (propriedade `cactus.agentes.imagem.hosts-permitidos`): o mesmo para o `agentes-service` ao baixar imagens de produto; vazia em `prod`, nenhuma imagem externa é baixada.

Os valores ficam no `deploy/.env` (modelo sem valores reais em `deploy/.env.example`). Nenhum deles tem padrão inseguro no compose.

## Aviso por push com o sistema fechado (opcional)

O histórico de alertas funciona sem configurar nada. Para o ERP avisar o celular/navegador mesmo fechado:
1. Exige HTTPS (o `Caddyfile` já cuida disso com domínio real) e, no iPhone, o ERP instalado na tela inicial.
2. Gere o par de chaves uma vez: `./gerar-vapid.sh >> .env` (a privada é segredo; guarde junto do `.env`) e, opcionalmente,
   `CACTUS_MOBILE_PUSH_CONTATO=mailto:voce@empresa.com.br` (o serviço de push usa para falar com você).
3. `docker compose up -d mobile-bff-service`. Cada usuário liga em "Alertas" > "Avisar também com o sistema fechado".
Quem sincronizou o alerta não recebe o aviso dele; os demais aparelhos da empresa, sim. Trocar as chaves invalida as
assinaturas existentes (cada usuário liga de novo).

## O que ainda depende de contratação ou decisão
- Pagamento online: **não há mais simulador em produção** — defina `CACTUS_LOJA_PAGAMENTO_GATEWAY` com um gateway real (ver acima); sem isso a cobrança falha.
- Frete: continua com provedor **simulado**.
- Aviso de margem baixa por e-mail: **desligado** até preencher `CACTUS_MOBILE_EMAIL_SMTP_*`, `CACTUS_MOBILE_EMAIL_FROM` e `CACTUS_MOBILE_EMAIL_MARGEM_DESTINATARIOS` (por empresa) no `.env`, com `CACTUS_MOBILE_COLETOR_HABILITADO=true`. Sai no horário da coleta de margem, só quando há alerta novo, sem valores; falha de envio não é repetida (o alerta fica no sistema).
- E-mail do pedido de compra, da proposta de venda e da cobrança: **desligados** até preencher `CACTUS_COMPRAS_EMAIL_*`, `CACTUS_VENDAS_EMAIL_*` e `CACTUS_FINANCEIRO_EMAIL_*` no `.env` (`SMTP_HOST`, `SMTP_USER`, `SMTP_PASSWORD`, `FROM`).
- E-mail da loja: **desligado** até preencher `CACTUS_LOJA_EMAIL_SMTP_HOST`, `..._USER`, `..._PASSWORD` e `CACTUS_LOJA_EMAIL_FROM` no `.env` (ver `.env.example`; porta 587 STARTTLS ou 465 SSL). Enquanto desligado, as mensagens são marcadas como enviadas sem sair. Falha de envio é repetida após 1 min, 5 min, 30 min e 2 h; na 5ª falha fica como FALHA. Configure SPF/DKIM do domínio no provedor.
- Documentos fiscais: emissão em **homologação**; produção exige certificado A1 e `CACTUS_FISCAL_PERMITIR_PRODUCAO`.
- Mudou o endereço do servidor: altere `CACTUS_HOST` no `.env` e rode `docker compose up -d --build`.

## Agentes de IA (opcional)

O `agentes-service` sobe junto com os demais, mas **a IA vem desligada**: cada empresa liga em Agentes de IA > "IA da empresa" (o plano funciona com ou sem IA).
- **Modelo local (sem custo por chamada, o dado não sai do servidor):** `docker compose --profile ia up -d ollama` e baixe os modelos uma vez:
  `docker compose exec ollama ollama pull qwen2.5:7b` e `docker compose exec ollama ollama pull qwen2.5vl:7b` (visão, usada para conferir fotos). Sem GPU funciona, só mais devagar; com GPU NVIDIA habilite o bloco `deploy` do serviço `ollama`.
- **Modelo de nuvem (opcional):** defina `CACTUS_AGENTES_ANTHROPIC_API_KEY` no `.env` (nunca no repositório). Sem a chave o perfil "Nuvem" fica indisponível.
- **Fonte de fotos com catálogo brasileiro (opcional):** `CACTUS_AGENTES_COSMOS_TOKEN`. Sem ele o agente usa só o Open Food Facts.
- A rodada automática roda todo dia às 3h (`CACTUS_AGENTES_CRON`); só empresas com a IA ligada e agentes ativos. Tudo que o agente propõe passa pela fila de aprovação por padrão.

### BYOK (chave própria de IA)

Opcional: a empresa pode trazer a própria chave de IA em nuvem, guardada **cifrada** no banco e nunca devolvida pela API. Vem desligada (`CACTUS_AGENTES_BYOK_HABILITADO=false`).
- `CACTUS_AGENTES_BYOK_CHAVE_MESTRA`: chave AES-256 em Base64 de 32 bytes. Gere com `openssl rand -base64 32`, guarde só no `deploy/.env` do servidor e **nunca commite**. Para rotacionar: ponha a chave antiga em `CACTUS_AGENTES_BYOK_CHAVE_MESTRA_ANTERIOR` e a nova em `CACTUS_AGENTES_BYOK_CHAVE_MESTRA`, recrie o `agentes-service`, confira no log "0 falha(s)" e esvazie a anterior.
- Em produção o `agentes-service` não sobe com o BYOK ligado sem a chave mestra.
- `CACTUS_AGENTES_BYOK_HOSTS`: hosts permitidos para provedores compatíveis com OpenAI (separados por vírgula, sem `https://`); obrigatório em produção com o BYOK ligado.
