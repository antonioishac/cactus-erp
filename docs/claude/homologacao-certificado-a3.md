# Certificado A3 em HOMOLOGAÇÃO — plano, backlog e cenários de teste (2026-12-23)

> ## ⚠️ USO AUTORIZADO SOMENTE EM HOMOLOGAÇÃO (tpAmb=2). Produção proibida sem nova autorização expressa do titular.
> O titular do certificado A3 (token USB) autorizou o uso **apenas** no ambiente de homologação da SEFAZ, para fechar as pendências fiscais que dependem de certificado. Nada neste plano autoriza emitir, cancelar, inutilizar ou consultar em produção (tpAmb=1). A empresa é tratada aqui como **"empresa de teste (certificado A3 de familiar)"**.

Este documento é o plano; nenhum certificado real foi usado e nenhuma conexão com a SEFAZ foi feita ao escrevê-lo.

## 0. Status de implementação (2026-12-23)

| Feature | Status | Observação |
|---|---|---|
| A3-01 | **Código+testes prontos; falta validação com token real** | `ProvedorCertificado` (`A1_ARQUIVO`, `WINDOWS_MY`, `PKCS11`), `CertificadoDigitalProvider` como despachante por alias, integração em `NfeConfigFactory`/`CactusNFeConfig` (KeyStore + alias, senha vazia para A3). |
| A3-02 | **Feito (NF-e direta + caminhos ACBr)** | `TravaSomenteHomologacao.verificar` nos serviços e em `NfeConfigFactory` (NF-e direta); `verificarViaAcbr` antes de qualquer comando ao ACBr Monitor em NFC-e (`emitir`), CT-e (`emitir`), MDF-e (`emitir`, `encerrar`, `cancelar`) e NFS-e (`emitir`). HML-SEG-01 automatizado para todos. |
| A3-07 | **Código+testes+tela prontos; falta rodar HML-DFE-01/02 com token real** | Distribuição DF-e e manifestação do destinatário, ver seção abaixo. |

**Configuração por alias** (`cactus.fiscal.certificados.<alias>.*`, env `CACTUS_FISCAL_CERTIFICADOS_<ALIAS>_*`): `tipo` (`A1_ARQUIVO` padrão | `WINDOWS_MY` | `PKCS11`), `thumbprint` (SHA-1 hex) ou `cn` para escolher o certificado, `pkcs11-biblioteca`/`pkcs11-slot`, `somente-homologacao` (padrão `true` para A3, `false` para A1) e `justificativa-liberacao-producao`. **Não existe campo de PIN**: no `WINDOWS_MY` o driver do Windows pede o PIN na hora de usar a chave; no `PKCS11` o PIN só é lido do console do processo local (sem console → erro `CERTIFICADO_PIN_INDISPONIVEL`). O `certificadoAlias` da empresa aponta para o alias e `tipoCertificado` (`A1`/`A3`) precisa combinar com ele.

**Segurança do token:** uma tentativa por operação; PIN recusado → `FISCAL_CERTIFICADO_PIN_INVALIDO` e o alias fica bloqueado no processo (nenhuma nova abertura até reiniciar), para nunca insistir; token ausente → `FISCAL_CERTIFICADO_TOKEN_INDISPONIVEL` (sem retry automático); vencido → `FISCAL_CERTIFICADO_INVALIDO`. Logs só trazem alias e tipo da exceção, nunca PIN nem mensagem do driver. A3 não é cacheado (reabre a cada operação). Desligar a trava num A3 exige `justificativa-liberacao-producao`; sem ela a trava continua e cada uso com a trava desligada gera um WARN `AUDITORIA FISCAL`.

**Testes** (`CertificadoA3Test`, `TravaSomenteHomologacaoIntegrationTest` com Testcontainers MySQL): KeyStore PKCS12 falso gerado em tempo de teste (nada commitado), A1 intacto, alias inexistente, tipo divergente, seleção por thumbprint/CN, vencido, PIN errado sem retry e com bloqueio, token ausente, PKCS11 sem console/biblioteca, trava em emissão/cancelamento/CC-e/consulta/inutilização, homologação passando pela trava, binding real das propriedades.

**Ainda não validado (precisa do token, só homologação):** assinatura e mTLS da biblioteca `wmixvideo/nfe` sobre KeyStore `Windows-MY` (SunMSCAPI) e `PKCS11`; o PIN com `WINDOWS_MY` só aparece no momento da assinatura, então um PIN errado ali surge como falha de assinatura/conexão (`CERTIFICADO_INVALIDO`), sem retry nosso.

### A3-07 — Distribuição DF-e e manifestação do destinatário (2026-12-23)
Feito sem certificado e sem conexão com a SEFAZ (cliente `wmixvideo/nfe` mockado nos testes; XMLs de retorno montados à mão a partir do leiaute).

- **Migration V17** (`dfe_controle_nsu`, `dfe_documento_recebido`, `dfe_evento_recebido`, `dfe_manifestacao`). Documento: uma linha por empresa+ambiente+chave (única); o procNFe promove um resumo, o resumo nunca rebaixa um procNFe. Evento: único por NSU. Manifestação: índice único (chave, tipo, `registrada`) só vale para as REGISTRADAS; rejeitadas ficam como trilha e não travam nova tentativa.
- **Controle de NSU**: `ultimo_nsu` só avança (nunca recua) e só depois de gravar o lote; lock pessimista na linha de controle serializa consultas da mesma empresa+ambiente. **137, 656, qualquer outra rejeição ou ultNSU = maxNSU** gravam `proxima_consulta_apos = agora + 1h` (piso fixo de 1h, `cactus.fiscal.dfe.intervalo-minimo-consulta` não desce disso). Dentro do intervalo a API responde **429** `FISCAL_DFE_CONSULTA_AGUARDAR` sem chamar a SEFAZ (vale também para consNSU/consChNFe). Falha de comunicação espera 10 min (`espera-apos-falha`), sem retry. Máximo de 5 lotes por execução (`max-lotes-por-consulta`); ao parar por esse limite com NSU ainda pendente não há bloqueio.
- **Trava**: toda chamada (consulta, consNSU, consChNFe, manifestação, ligar agendamento) chama `TravaSomenteHomologacao.verificar` antes de qualquer leitura do controle, acesso ao token ou SEFAZ; `NfeConfigFactory` repete a checagem. Produção com alias A3 → 422 `FISCAL_CERTIFICADO_SOMENTE_HOMOLOGACAO`. Ambiente vazio/desconhecido da configuração é tratado como HOMOLOGACAO.
- **API** (`/api/v1/dfe`; consulta = `FISCAL_CONSULTAR`, ações = `FISCAL_GERENCIAR`): `GET /documentos` (filtros empresa, situação da manifestação, busca), `GET /documentos/{id}`, `/xml`, `GET /controle`, `POST /consultas` (distNSU), `POST /consultas/nsu`, `POST /consultas/chave`, `PUT /controle/agendamento`, `POST /documentos/{id}/manifestacoes` (201 nova; 200 se já registrada, sem enviar), `GET /documentos/{id}/manifestacoes`.
- **Manifestação**: CIENCIA 210210, CONFIRMACAO 210200, DESCONHECIMENTO 210220, NAO_REALIZADA 210240 (justificativa 15-255, só neste). Depois de uma conclusiva nenhuma outra (409 `FISCAL_DFE_MANIFESTACAO_CONFLITO`). cStat 135 = registrada; 573 (duplicidade) também conta como registrada.
- **Job**: `DfeAgendamento`, só existe com `cactus.fiscal.dfe.agendamento.habilitado=true` (padrão false) e só consulta empresas marcadas via `PUT /controle/agendamento`; pula quem está no intervalo; uma empresa com erro não afeta as outras e não é repetida. `@TarefaUnica` (uma réplica por vez).
- **Tela**: `/fiscal/dfe` (lista com situação da manifestação, botões de ciência/confirmar/desconhecer/não realizada, XML, botão Consultar SEFAZ desabilitado dentro do intervalo).
- **Testes**: unitários (`InterpretadorDocumentoDfeTest`, `SefazDistribuicaoDfeTest`, `SefazManifestacaoDestinatarioTest`, `DistribuicaoDfeServiceTest`, `ManifestacaoDestinatarioServiceTest`, `ArmazenadorDfeTest`, `DfeAgendamentoTest`) e `DfeDistribuicaoManifestacaoIntegrationTest` (HTTP + Testcontainers MySQL: idempotência, 429, 409, 422 em produção A3 sem tocar na SEFAZ, permissões); frontend `dfe.test.tsx`.
- **Falta (humano com o token, só homologação)**: HML-DFE-01 (consulta por último NSU, conferir 138/137 e que o NSU avança) e HML-DFE-02 (ciência/confirmação sobre NF-e de teste destinada à empresa). Não repetir consulta antes do `proxima_consulta_apos` mostrado na tela.

### Trava nos caminhos ACBr Monitor (2026-12-23)
O certificado usado pelo ACBr fica no `ACBrMonitor.ini`, invisível ao fiscal-service. Por isso `verificarViaAcbr(config, ambiente)` é mais estrita que `verificar`: busca a configuração fiscal da empresa (`certificadoAlias`/`tipoCertificado`) e, se o ambiente do documento **ou** o `ambienteFiscal` corrente da empresa for PRODUCAO e a empresa for A3 (tipo `A3` ou alias de tipo A3), recusa com 422 `FISCAL_CERTIFICADO_SOMENTE_HOMOLOGACAO` **mesmo que a trava do alias tenha sido liberada** (não dá para provar qual certificado o ACBr usará). Empresa A1 segue a regra normal do alias. A checagem ocorre antes de mudar a situação do documento e antes de chamar o cliente TCP. Cobertura: `TravaSomenteHomologacaoAcbrTest` (unitário) e `TravaSomenteHomologacaoAcbrIntegrationTest` (Spring + Testcontainers MySQL, `AcbrMonitorClient` mockado: produção bloqueada sem nenhum comando enviado; homologação chega ao ACBr). Fora de escopo: o emissor de NFC-e do `cactus-pdv` usa o ACBr local do próprio PDV (outro processo/certificado) e não passa pelo fiscal-service; DFe distribuição/manifestação (A3-07) nasceram já atrás da trava.

## 1. Regras de uso e segurança

1. **Dados do titular fora do repositório.** Nome, CNPJ, IE, endereço e qualquer dado pessoal da empresa/familiar não entram em código, seed versionado, testes, docs, commits, issues ou logs. Use sempre "empresa de teste (certificado A3 de familiar)". O seed (A3-03) roda só em banco LOCAL, com dados lidos de variáveis de ambiente do operador.
2. **PIN/senha nunca persistem.** O PIN do token é digitado **só pelo humano**, no diálogo do driver/Windows. Nunca em arquivo, `application.yml`, variável de ambiente, argumento de linha de comando, log, commit, chat com o agente ou teste. Nada de PIN em configuração PKCS#11. O agente não pede nem recebe o PIN.
3. **No máximo 2 tentativas de PIN.** Tokens A3 bloqueiam após poucas tentativas erradas (geralmente 3). Se a segunda falhar, parar e deixar o humano conferir o PIN no utilitário do fabricante. Nenhum retry automático de PIN no código; falha de PIN vira erro explícito e **não** repete.
4. **Trava de ambiente.** O alias/perfil do certificado A3 só aceita `tpAmb=2`. Qualquer tentativa de `tpAmb=1` é recusada antes de abrir sessão com o token (A3-02). `CACTUS_FISCAL_PERMITIR_PRODUCAO` continua `false`.
5. **XMLs e evidências mascarados.** Não commitar XML com dados reais. Evidência = cStat, xMotivo, nProt/chave **mascarados** (ex.: UF + modelo + série + 6 primeiros e 4 últimos dígitos) e, quando preciso, XML com CNPJ/IE/razão/endereço/destinatário trocados por placeholders. XMLs brutos ficam fora do git (pasta local ignorada).
6. **Token em uso exclusivo.** Um processo por vez usa o token; ele fica fisicamente com o humano e é removido ao fim da sessão de teste.
7. **Homologação não vale nada fiscalmente**, mas o certificado é real: tratar o token como credencial de produção (sem emprestar, sem deixar plugado sem necessidade, sem tentar acesso fora dos webservices de homologação).
8. **Rastreabilidade.** Cada sessão de teste registra data, cenário, cStat e resultado em `BACKLOG.md`/doc, sem dados reais.

## 2. Checklist de pré-requisitos (o usuário fornece)

| # | Item | Observação |
|---|------|-----------|
| 1 | UF e código IBGE do município do estabelecimento | Define o webservice de homologação e `cMunFG`. |
| 2 | IE habilitada para NF-e e NFC-e (credenciamento na SEFAZ da UF) | Sem credenciamento NFC-e a rejeição é esperada (útil p/ HML-NFCE-03, mas bloqueia o caso feliz). |
| 3 | Regime/CRT | **Empresa ME provavelmente Simples Nacional (CRT 1/2).** Ver limitação abaixo. |
| 4 | CSC e idCSC **de homologação** da NFC-e | Emitidos no portal da SEFAZ da UF. Só entram em variável de ambiente/cofre local, nunca no git. |
| 5 | Série e faixa de numeração de homologação | Série dedicada (ex.: 900+), para não colidir com produção real da empresa. |
| 6 | Fabricante/modelo do token e driver instalado | Ex.: SafeNet/Gemalto, Watchdata, Certisign etc. Driver (CSP/minidriver ou biblioteca PKCS#11) precisa estar instalado e o token reconhecido. |
| 7 | Certificado visível no repositório do Windows (`certmgr.msc` → Pessoal) | Necessário para o provider `Windows-MY`; o PIN é pedido no uso da chave. |
| 8 | Validade e cadeia ICP-Brasil | Conferir validade, AC emissora e cadeia confiável na máquina. |
| 9 | Cadeia TLS dos webservices de homologação da UF | Gerar via `GeradorCadeiaCertificados` (ferramenta de operador; a cadeia nunca é baixada em tempo de execução) e configurar `CACTUS_FISCAL_CADEIA_HOMOLOGACAO_ARQUIVO/_SENHA`. |
| 10 | Conectividade | Saída HTTPS para os webservices de homologação da UF e da SVRS/AN (DFe distribuição, manifestação). |
| 11 | Dados fiscais de teste do destinatário | Destinatário **fictício** aceito pela homologação (nome padrão "NF-E EMITIDA EM AMBIENTE DE HOMOLOGACAO - SEM VALOR FISCAL"). |
| 12 | Responsável técnico (CNPJ/contato/e-mail/telefone) | `cactus.fiscal.responsavel-tecnico.*`; usar os da Cactus Digital, não os do titular. |

### Limitação: regime Simples Nacional × IBS/CBS
Hoje o `fiscal-service` só preenche o grupo IBS/CBS (UB/W03) para **CRT 3**. A NT 2025.002-RTC diz que as regras para CRT 1/2/4 sairão em NT futura; empresa ME no Simples não exercita esse caminho. **Alternativas:** (a) validar IBS/CBS só contra uma empresa de teste CRT 3 — para isso é preciso outro certificado/IE de Regime Normal em homologação, ou emitir com o certificado A3 declarando CRT 3 apenas no ambiente de homologação **se a SEFAZ da UF aceitar** (confirmar antes; é só homologação, sem valor fiscal, mas o emitente fica inconsistente com o cadastro — registrar como risco); (b) deixar a validação IBS/CBS (A3-09) bloqueada até haver NT do Simples (obrigatório 04/01/2027 segundo a agenda divulgada, texto da NT ainda a confirmar) ou certificado de Regime Normal. Os demais cenários (autorização, cancelamento, inutilização, NFC-e, DFe) independem do regime.

## Execução em homologação (SEFAZ-SP, A1, 2026-12-31)

| Cenário | Resultado |
|---|---|
| HML-NFE-01 | OK (cStat 100) |
| HML-DANFE | OK; defeitos visuais (BACKLOG A3-10) corrigidos no código, falta repetir |
| HML-NFE-03 | OK (409 no ERP; reenvio reconciliado, cStat 100) |
| HML-NFE-07 | OK (135, nSeqEvento 1 e 2) |
| HML-NFE-04 | OK (135) |
| HML-NFE-02 | **Falhou**: nota autorizada (cStat 100) |
| HML-NFE-06 | OK (DISPENSADA em SP) |
| HML-DFE-01 | OK (137) |
| HML-NFE-05/08/09, HML-DFE-02 | Não executados |

**Causa do HML-NFE-02** (conferida no XML armazenado e no banco): o script criava o destinatário como pessoa física com IE inválida, mas o `cadastro-base-service` só gravava IE de pessoa jurídica e descartava a de pessoa física sem erro. O XML saiu como não contribuinte (`indIEDest=9`), válido para a SEFAZ. Correção: `pessoa_fisica.inscricao_estadual` (V24, produtor rural), campo nas telas de cliente/fornecedor/transportadora, e `ClienteFiscalDTO.contribuinteIcms()` no fiscal (IE sem dígitos, como "ISENTO", não é contribuinte). Exige reiniciar cadastro-base e fiscal antes de repetir o cenário; o `preparar` agora para se a IE não for gravada.

## 3. Features de backlog (A3-xx)

Todas: **USO AUTORIZADO SOMENTE EM HOMOLOGAÇÃO (tpAmb=2). Produção proibida sem nova autorização expressa do titular.**

### A3-01 — Suporte a certificado A3 no `fiscal-service` (mantendo A1)
- **Escopo:** novo provider de certificado por alias: `A1_ARQUIVO` (atual, `CACTUS_FISCAL_CERTIFICADOS_<ALIAS>_ARQUIVO/_SENHA`), `WINDOWS_MY` (KeyStore `Windows-MY`, certificado por thumbprint/CN no alias) e `PKCS11` (opcional, biblioteca do driver). A chave privada nunca sai do token; PIN pedido pelo driver (diálogo do SO), jamais lido pela aplicação.
- **Aceite:** alias A1 continua funcionando (testes existentes verdes); alias A3 assina e abre mTLS com a SEFAZ de homologação; sem PIN/senha em config/log/dump; token ausente/PIN errado/certificado vencido → erro de domínio claro, sem retry de PIN e sem travar o token.
- **Dependências:** pré-requisitos 6–8; biblioteca de NF-e (`wmixvideo/nfe`) aceitando `KeyStore`/`PrivateKey` externos (verificar; senão adaptador de `SSLContext`/assinatura).
- **Risco:** alto — provider `Windows-MY` só existe no Windows; operação headless/servidor Linux não suporta A3 desse modo (documentar). Assinatura com chave A3 é lenta (pool/concorrência 1).

### A3-02 — Trava "somente homologação" por alias/perfil
- **Escopo:** propriedade por alias (`ambienteMaximo=HOMOLOGACAO`) e/ou perfil `a3-homologacao`; validação central antes de qualquer chamada SEFAZ e antes de abrir o token: `tpAmb=1` → 422 `FISCAL_CERTIFICADO_SOMENTE_HOMOLOGACAO`. Também recusa URLs de produção.
- **Aceite:** teste automatizado prova que nenhum caminho (NF-e, NFC-e, CT-e, MDF-e, DFe, eventos, inutilização) chega a produção com esse alias; teste da trava falha se alguém remover a checagem.
- **Dependências:** A3-01. **Risco:** médio — esquecer um caminho (ex.: ACBr) deixaria a trava furada; cobrir por teste de arquitetura/varredura.

### A3-03 — Seed da empresa de teste e configuração fiscal (banco LOCAL)
- **Escopo:** script/runner **não versionado com dados reais** (valores via env do operador) que cria no MySQL local a empresa "empresa de teste (certificado A3 de familiar)", filial, configuração fiscal (UF, IBGE, IE, CRT, série de homologação, CSC/idCSC por env, `certificadoAlias` A3, ambiente=2), produto/destinatário fictícios. Segue o padrão de usuário temporário E2E: criar, usar, apagar.
- **Aceite:** reexecutável (idempotente) e removível; nenhum dado real no git; `git grep` por CNPJ/IE da empresa não acha nada.
- **Dependências:** pré-requisitos 1–5. **Risco:** baixo; vazamento de dado real por commit acidental → `.gitignore` do arquivo de valores.

### A3-04 — NF-e (modelo 55): autorização, consulta, duplicidade 204, cancelamento, inutilização, CC-e
- **Aceite:** cenários HML-NFE-01 a 08 executados e registrados; consulta por chave após timeout recupera a nota sem reemitir; duplicidade 204 tratada como sucesso idempotente; numeração só avança em caso de uso real.
- **Dependências:** A3-01, A3-02, A3-03, cadeia TLS (item 9). **Risco:** médio — rejeições dependem de regras da UF.

### A3-05 — NFC-e (modelo 65) com CSC: PDV e Loja
- **Escopo:** emissão e cancelamento da NFC-e do PDV (hoje via ACBr/INI no PDV) e da Loja Virtual; QR-Code com CSC/idCSC de homologação; decidir se migra para biblioteca Java como a NF-e.
- **Aceite:** HML-NFCE-01 a 04; QR-Code consultável na URL de homologação da UF; cancelamento do PDV funcionando (hoje pendente de certificado).
- **Dependências:** A3-01..03, pré-requisito 4. **Risco:** médio-alto — regra de NFC-e varia por UF; Loja só emite Simples (recusa CRT 3).

### A3-06 — CT-e e MDF-e (decidir ACBr × biblioteca Java)
- **Escopo:** hoje usam ACBr Monitor (CT-e com layout `CTe.INI` não confirmado). Decisão a registrar: migrar para biblioteca Java (como NF-e) ou validar o INI com ACBr real. Empresa de teste precisa estar credenciada para CT-e/MDF-e na UF (pode **não** estar → cenário bloqueado, registrar).
- **Aceite:** HML-MDFE-01/02, HML-CTE-01/02 (autorização e encerramento/cancelamento) ou registro formal de "empresa não credenciada".
- **Dependências:** A3-01..03, credenciamento. **Risco:** alto — layout CT-e INI desconhecido; credenciamento fora do nosso controle.
- **Status (2026-12-23):** decisão = biblioteca Java (a mesma `com.github.wmixvideo:nfe`, agora 5.1.17, que traz `mdfe3` e `cte400`; não há artefatos `mdfe`/`cte` separados). **MDF-e e CT-e migrados**: `EmissorMdfe`/`EmissorCte` → `SefazEmissor*` (padrão) ou `AcbrEmissor*` (`cactus.fiscal.mdfe.provedor=acbr` / `cactus.fiscal.cte.provedor=acbr`), `MdfeDocumentoBuilder` (3.00, intra-UF) e `CteDocumentoBuilder` (4.00, normal; ICMS00/45/90 e ICMSSN), tudo atrás da trava somente-homologação, testado com `WSFacade` mockado e XSD. Premissas a conferir na homologação: MDF-e `tpTransp=ETC`, `tpRod=06`, `tpCar=02`; CT-e com infDoc (NF-e por chave ou "outros", sem misturar; sem documentos → 422) e cancelamento 110111 (`POST /api/v1/ctes/{id}/cancelar`, só AUTORIZADA, até 7 dias, sem MDF-e ativo, V18); sem expedidor/recebedor, cobrança e IBS/CBS; CST 20/60 recusados.

### A3-07 — Manifestação do destinatário e distribuição DFe (NSU)
- **Aceite:** HML-DFE-01/02: consulta por NSU/último NSU sem repetir faixa nem estourar o limite de consumo indevido (cStat 656); manifestação (ciência/confirmação/desconhecimento) sobre nota de teste.
- **Dependências:** A3-01..03, AN/SVRS acessível. **Risco:** médio — bloqueio por consumo indevido; guardar `ultNSU`.

### A3-08 — Catálogo de rejeições cStat com mensagens amigáveis
- **Escopo:** tabela cStat → causa provável, ação sugerida, se é reprocessável. Alimentada pelos cStat reais observados nos cenários.
- **Aceite:** ≥ cStat dos cenários HML-* mapeados; tela/API devolve mensagem amigável + cStat/xMotivo original; teste unitário de cada mapeamento.
- **Dependências:** A3-04/05. **Risco:** baixo.

### A3-09 — Validação IBS/CBS (grupo UB/W03) contra SEFAZ homologação
- **Aceite:** HML-IBS-01 (aceito) e HML-IBS-02 (rejeição proposital, ex.: cClassTrib inválido) com regime que permita (CRT 3). Se só houver certificado Simples: item **bloqueado** com a limitação da seção 2.
- **Dependências:** A3-04/05, regime CRT 3 em homologação. **Risco:** alto — NT do Simples não publicada; CBS 2027 sem alíquota confirmada.

### A3-10 — DANF-E/DANFCE oficial
- **Aceite:** PDF gerado a partir do XML autorizado em homologação, conferido visualmente (chave, protocolo, QR-Code, marca "SEM VALOR FISCAL"); sem dados reais no repositório.
- **Dependências:** A3-04/05. **Risco:** baixo-médio (biblioteca de DANFE × geração própria).
- **Status (2026-12-31):** DANF-e próprio (JasperReports) copia do `nfeProc` o nome do destinatário, `dhRecbto`, `orig`, `modFrete`, `infCpl` e `dup`. XML: `infCpl` com o texto do Simples (CRT 1/4; Resolução CGSN 140, arts. 59/60) e `cobr` em venda a prazo (`FaturaNfeService`, mesma divisão das contas a receber, em centavos). Validado no XSD e por render; **não** transmitido: repetir HML-DANFE após reiniciar o `fiscal-service`, com venda a prazo (observar rejeições 851–857).

### A3-11 — Evidências de teste sem dados reais
- **Escopo:** modelo de relatório por sessão (cenário, data, cStat, xMotivo, chave mascarada, resultado) e rotina de máscara de XML.
- **Aceite:** todas as evidências do doc usam o modelo; revisão antes de commit confirma ausência de CNPJ/IE/nome/PIN. **Dependências:** nenhuma. **Risco:** baixo.

## 4. Matriz de cenários de teste

Pré-condições comuns (**PC**): token plugado e reconhecido; certificado válido no Windows-MY; alias A3 com `tpAmb=2`; empresa de teste semeada em banco local; cadeia TLS de homologação configurada; webservice de homologação disponível. A evidência de todo cenário segue A3-11 (cStat/xMotivo/chave mascarados).

| ID | Cenário | Pré-condição (além de PC) | Passos | Resultado esperado | Evidência |
|----|---------|---------------------------|--------|--------------------|-----------|
| HML-NFE-01 | Autorização feliz | Produto/destinatário fictícios; série HML | Emitir NF-e → assinar → autorizar | cStat 100, protocolo, XML com protNFe | cStat, chave mascarada, XML mascarado |
| HML-NFE-02 | Rejeição por IE | IE do destinatário/emitente propositalmente inválida | Emitir | cStat de rejeição de IE (ex.: 209/230 conforme caso); nota não autorizada, número não perdido indevidamente; mensagem amigável | cStat, xMotivo, mensagem exibida |
| HML-NFE-03 | Duplicidade 204 + consulta | NF-e já autorizada (01) | Reenviar mesma nota / simular timeout | cStat 204 tratado como sucesso idempotente; consulta por chave devolve 100 e o sistema reconcilia sem emitir de novo | cStat 204 e 100, chave mascarada |
| HML-NFE-04 | Cancelamento no prazo | NF-e autorizada recente | Cancelar com justificativa ≥ 15 caracteres | Evento 110111 aceito (cStat 135); situação "cancelada" | cStat, protocolo do evento mascarado |
| HML-NFE-05 | Cancelamento fora do prazo | NF-e autorizada além do prazo da UF (ou prazo ajustado em teste) | Cancelar | Rejeição cStat 155 (ou equivalente); sistema orienta alternativa (devolução/NF complementar) | cStat 155, mensagem |
| HML-NFE-06 | Inutilização de faixa | Faixa não utilizada na série HML | Inutilizar N–M com justificativa | cStat 102; numeração marcada inutilizada; reemissão não reutiliza | cStat, faixa |
| HML-NFE-07 | Carta de correção (CC-e) | NF-e autorizada | Enviar CC-e (≥ 15 caracteres, sem alterar campos vedados) | Evento 110110 aceito (135); sequência incrementa; segunda CC-e usa nSeqEvento 2 | cStat, nSeqEvento |
| HML-NFE-08 | Contingência/indisponibilidade SEFAZ | Simular indisponibilidade (WS inacessível/timeout) | Emitir | Erro tratado, sem perder a nota nem duplicar número; consulta posterior reconcilia; contingência (se implementada) marca tpEmis correto | log sem PIN, estado da nota |
| HML-NFE-09 | Certificado vencido / PIN errado / token ausente | Variações: (a) token removido, (b) **PIN errado no máx. 1 vez, pelo humano**, (c) certificado vencido (usar cópia/certificado de teste vencido, não o do titular) | Tentar emitir | Erro de domínio claro para cada caso; **sem retry de PIN**; token não bloqueado (contador de tentativas conferido pelo humano ao fim); nenhum PIN em log | mensagem de erro, confirmação do humano |
| HML-NFC-10 | NFC-e autorização com CSC | CSC/idCSC de homologação; credenciamento NFC-e | Emitir NFC-e no PDV/Loja | cStat 100; QR-Code com hash do CSC correto e consultável | cStat, URL do QR mascarada |
| HML-NFC-11 | NFC-e cancelamento | NFC-e autorizada | Cancelar no PDV | Evento aceito (135); PDV marca cancelada | cStat, estado no PDV |
| HML-NFC-12 | NFC-e rejeição por CSC inválido | CSC propositalmente errado | Emitir | Rejeição de QR-Code/CSC (ex.: cStat 395/464); mensagem amigável apontando configuração do CSC | cStat, mensagem |
| HML-MDFE-01 | MDF-e feliz + encerramento | Credenciamento MDF-e; CT-e/NF-e vinculada | Emitir → autorizar → encerrar | cStat 100; encerramento 135; sem MDF-e aberto | cStat, chave mascarada |
| HML-CTE-01 | CT-e feliz | Credenciamento CT-e; decisão A3-06 | Emitir → autorizar | cStat 100 | cStat, chave mascarada |
| HML-CTE-02 | CT-e cancelamento | CT-e autorizado | Cancelar | Evento aceito | cStat |
| HML-DFE-01 | Distribuição DFe por NSU | `ultNSU` persistido | Consultar a partir do último NSU | cStat 138 com documentos ou 137 sem; `ultNSU` avança; sem repetir faixa | cStat, NSU inicial/final |
| HML-DFE-02 | Manifestação do destinatário | NF-e de teste destinada à empresa | Registrar ciência/confirmação | Evento aceito (135) | cStat |
| HML-IBS-01 | IBS/CBS grupo UB aceito | Empresa CRT 3 em homologação (ver limitação), produto com cClassTrib válido | Emitir NF-e com IBS/CBS | cStat 100; totais W03 coerentes | cStat, totais |
| HML-IBS-02 | IBS/CBS rejeitado | Mesmo regime; dado inválido proposital | Emitir | Rejeição com regra RV/UB específica e mensagem amigável | cStat, regra |
| HML-SEG-01 | Trava de homologação | Alias A3 | Tentar `tpAmb=1` (sem chamar SEFAZ real) | 422 `FISCAL_CERTIFICADO_SOMENTE_HOMOLOGACAO`, token nem é aberto | resposta da API, teste automatizado |

> HML-SEG-01 é puramente local e roda mesmo sem token.

## 5. Ordem sugerida

A3-11 → A3-02 → A3-01 → A3-03 → A3-04 → A3-08 → A3-05 → A3-07 → A3-10 → A3-06 → A3-09. Itens independentes de certificado (A3-02, A3-08 parcial, A3-11) podem avançar já.

## 6. CT-e e MDF-e: QR Code e revisão contra o MOC (2026-12-31)

Fontes: MOC on-line (`moc.sped.fazenda.pr.gov.br`, regras de validação CT-e e MDF-e) e URLs de `dfe-portal.svrs.rs.gov.br/CTe/Servicos` e `/Mdfe/Servicos`.

**QR Code**
- CT-e: `<URL da UF da chave>?chCTe=<chave>&tpAmb=<1|2>`; SP (e SVSP) usa `https://homologacao.nfe.fazenda.sp.gov.br/CTeConsulta/qrCode` e `https://nfe.fazenda.sp.gov.br/CTeConsulta/qrCode`.
- MDF-e: `https://dfe-portal.svrs.rs.gov.br/mdfe/qrCode?chMDFe=<chave>&tpAmb=<1|2>` (todas as UFs, os dois ambientes).
- Contingência (CT-e offline/EPEC, MDF-e offline) acrescenta `&sign=` (RSA SHA-1 da chave, Base64). A biblioteca gera; o ERP só emite em modo normal.

**Armadilhas que causariam as próximas rejeições** (corrigidas)
- Simples Nacional, produção desde 14/12/2026: `imp/IBSCBS` com `gTribSN` e sem `gIBSCBS` (1100/1101).
- SP não aceita tomador `indIEToma=2`: cliente "ISENTO" vai como 9. Nas UFs que aceitam, a IE precisa ser o literal `ISENTO`.
- CFOP: 5/6 pelo trajeto, x932 quando começa fora da UF do emitente, x357 para não contribuinte.
- MDF-e de prestador: `tpTransp` proibido sem proprietário do veículo; seguro, `prodPred`, `infCIOT` e `infContratante` obrigatórios; um só CT-e é "lotação" (NCM, `infLotacao`, `infPag`).

**Para o teste em homologação (dados que só o usuário tem)**
- Empresa credenciada como emitente de CT-e e MDF-e na SEFAZ-SP (rejeição 203).
- RNTRC real na transportadora (8 dígitos) e peso ou volumes no frete da venda.
- MDF-e: CIOT (12 dígitos), seguradora, apólice, averbação e, com um CT-e só, NCM e chave PIX/conta.
- MDF-e aberto para a mesma placa bloqueia o próximo (611/686): encerrar depois de cada teste.

## Resultados de 2027-01-02 (certificado A1, só homologação)

| Cenário | Resultado |
|---|---|
| NF-e: IE de destinatário inválida (HML-NFE-02) | OK, rejeição cStat 210 |
| NF-e a prazo com fatura/duplicatas e DANF-e | OK, cStat 100 |
| NF-e: cancelamento fora do prazo (HML-NFE-05) | OK, cStat 155 |
| MDF-e de carga própria: emitir, encerrar, cancelar (HML-MDFE-01) | OK |
| NFC-e no PDV: status, autorizar, DANFE, cancelar | OK (cStat 100 e 135) |
| NFC-e no PDV: inutilizar | Não se aplica em SP (cStat 998, serviço desativado) |
| CT-e | Não autorizado: cStat 230, emitente sem credenciamento de CT-e (a empresa não é transportadora) |

Pendentes: manifestação do destinatário (HML-DFE-02, exige NF-e de terceiro), IBS/CBS no regime normal (exige CRT 3), contingência e erros de certificado.
