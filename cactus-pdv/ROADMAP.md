# Roadmap de desenvolvimento — Cactus PDV

Backlog vivo do projeto. Atualizar este arquivo conforme itens forem
concluídos ou a prioridade mudar — é o documento de referência para "o que
falta" e "o que já foi feito", complementando as fases descritas no
`CLAUDE.md`.

Última revisão: 2026-08-22.

## Legenda

- ✅ Implementado (código existe e cobre o essencial do item)
- 🔜 Próximo passo ativo
- ⏳ Pendente (ainda não iniciado)
- ⚠️ Risco/decisão em aberto

## Passo 0 — Consolidação (sem prazo definido, a critério do usuário)

- ⚠️ Grande volume de arquivos novos não commitados na branch
  `feature/migrate-mysql` (entidades/serviços das fases 3 e 4). Usuário
  decidiu adiar o commit — retomar quando fizer sentido.
- ⏳ Confirmar que `mvnw clean compile` passa limpo antes de iniciar a fase 5.
- ⏳ Nenhuma migration/Flyway existe (`ddl-auto=none`); toda tabela nova
  (estoque, licenciamento se precisar de algo além de `PDV_CONFIGURACAO`)
  precisa ser criada manualmente no MySQL e documentada no `PDV.md`.

## Fases 1-4 — ✅ Implementadas

Login/sessão, operação de caixa completa (sangria/suprimento/desconto com
alçada/conferência), catálogo avançado (grupos/faixas de preço/imagens) e
mesas/comandas/delivery já têm entidade + repository + service + controller
no código atual. Não são o foco agora; retomar apenas se surgir bug ou
lacuna pontual durante o uso.

## Fase 5 — Estoque como livro-razão ✅ implementado (2026-08-22)

Hoje `PRODUTO.QUANTIDADE_ESTOQUE` é só um saldo corrente, sobrescrito a cada
venda — sem histórico. Objetivo: transformar em livro-razão auditável.

- [x] Tabela `ESTOQUE_MOVIMENTO` desenhada no `PDV.md` — colunas: `ID`,
      `ID_PRODUTO`, `TIPO_MOVIMENTO` (E=Entrada, S=Saída, A=Ajuste,
      P=Perda, D=Devolução), `QUANTIDADE`, `QUANTIDADE_ANTERIOR`,
      `QUANTIDADE_NOVA`, `ID_PDV_VENDA_DETALHE` (nullable), `ID_OPERADOR`,
      `DATA_MOVIMENTO`, `HORA_MOVIMENTO`, `OBSERVACAO`, `ID_DISPOSITIVO`.
- [x] Tabela aplicada no MySQL local (2026-08-22) — `SHOW CREATE TABLE
      ESTOQUE_MOVIMENTO` confere com o DDL do `PDV.md`. FKs pra `PRODUTO`,
      `PDV_VENDA_DETALHE` e `PDV_OPERADOR` validadas.
- [x] Entidade `EstoqueMovimento` + enum `TipoMovimentoEstoque`.
- [x] `EstoqueMovimentoRepository`.
- [x] `EstoqueMovimentoService` — método central `registrarMovimento(...)`,
      único ponto que deve alterar `PRODUTO.QUANTIDADE_ESTOQUE`.
- [x] Plugado em `VendaService.finalizarVenda` — baixa de estoque por item
      ativo com `MOVIMENTA_ESTOQUE=S` gera registro de movimento (`S`) via
      `registrarSaidaPorVenda`, idempotente (não duplica se reprocessado).
- [ ] Devolução (fase 8) ainda não reaproveita o mecanismo (`D`) — service
      já suporta, falta a tela/fluxo de devolução chamar.

## Fase 5.5 — Licenciamento / trava de mensalidade ✅ implementado em modo local (2026-08-22)

Design completo em `LICENCIAMENTO.md`. Status:

- [x] `LicencaService` — lê `PDV_CONFIGURACAO.PLANO_SITUACAO` via
      `PdvConfiguracaoRepository`, fail-open pra `A` quando não configurado
      (não trava instalação existente sem essa etapa feita).
- [x] Gate único em `PdvMovimentoService.abrirMovimento` — cobre tanto
      `LoginController` (fluxo ABRIR_MOVIMENTO) quanto
      `IniciarMovimentoController`, já que os dois passam por esse método.
      Bloqueia só quando `B`; movimento já aberto não é afetado.
- [x] Aviso quando `I` — `Alert` (WARNING) no `LoginController` logo após
      autenticar, antes de navegar. **Simplificação consciente**: o design
      original previa banner persistente na tela principal (Pdv4); optei
      por um alerta pontual no login pra não mexer no `Pdv4Controller`
      (arquivo grande, fora do escopo desta rodada). Revisitar se o aviso
      pontual não for suficiente na prática.
- [x] Auditoria de transição de estado (2026-08-23) — `LICENCA_CACHE`
      ganhou `SITUACAO_ANTERIOR`/`DISPOSITIVO` (`ALTER TABLE` aplicado no
      MySQL local) + nova origem `L` (leitura local, sem retaguarda
      configurada). `LicencaService.gravarCache` agora persiste toda
      transição real de estado: verificação remota (R) sempre grava (é o
      que sustenta `DATA_HORA_VERIFICACAO` da janela de tolerância);
      bloqueio forçado por tolerância expirada (F, antes só logava em
      `LOGGER.warn`) e leitura 100% local (L) só gravam quando a situação
      muda em relação à última linha conhecida, pra não inundar a tabela
      a cada consulta idêntica. `LicencaCacheRepository` ganhou
      `findFirstByOrigemInOrderByIdDesc` pra isolar R/F (janela de
      tolerância) de L (não deve resetar contagem de dias offline).
- [x] Cache local com timestamp e janela de tolerância offline (5-7 dias,
      configurável via `cactus.pdv.licenca.tolerancia-dias`) — **esta
      entrada estava desatualizada nesta revisão do roadmap**: o código já
      implementa isso (`LicencaCache`/`LicencaCacheRepository`/
      `LicencaService`, ver item de auditoria acima). `RetaguardaLicencaClient`
      tenta consulta remota primeiro; sem endpoint real configurado (o
      Cactus ERP/retaguarda ainda não existe), `estaConfigurado()` retorna
      falso e `LicencaService` cai direto pro modo 100% local (item abaixo)
      — não há, hoje, nenhuma instalação real usando o caminho remoto/cache
      ainda, mas o mecanismo está pronto pra quando o endpoint existir.

## Fase 6 — Fiscal 🔜 protocolo validado contra documentação oficial (2026-08-23), AINDA NÃO testado contra instância rodando

Decisões já travadas: ver "Decisões técnicas travadas" no `CLAUDE.md` (ACBr
Monitor, NFC-e principal / SAT-MFE contingência).

- [x] `PdvConfiguracao` estendida com `acbrMonitorEndereco`/`acbrMonitorPorta`/
      `moduloFiscalPrincipal`/`moduloFiscalContingencia`.
- [x] **Reescrito (2026-08-23) com protocolo validado contra documentação
      oficial do projeto ACBr** (acbr.sourceforge.io/ACBrMonitor +
      cliente Java de referência da comunidade,
      github.com/edsonmoretti/JConnACBRMonitorPlus) — correções em relação
      à versão anterior (que era 100% especulativa):
  - `AcbrMonitorClient`: terminador de comando é `CRLF.CRLF` (não `\n`
    simples), terminador de resposta é o byte ETX/`CHR(3)` (não heurística
    de linha em branco), charset Windows-1252.
  - `AcbrComandoFiscalBuilder`: reescrito do zero. O protocolo real da NFC-e
    **não é** uma sequência de comandos por item — é um único comando
    `NFe.CriarEnviarNFe(<caminho.ini>, lote, ...)` com o documento inteiro
    num arquivo INI (layout `NFCe.INI` do ACBr: seções `[Identificacao]`,
    `[Emitente]`, `[Destinatario]`, `[ProdutoNNN]`, `[ICMSNNN]`,
    `[PISNNN]`, `[COFINSNNN]`, `[Total]`, `[pagNNN]`). SAT/MFE têm layouts
    de comando próprios, diferentes — não implementados (lança
    `UnsupportedOperationException`, tratado como falha normal pelo
    `EmissaoFiscalService`).
  - `EmissaoFiscalService`: agora extrai `ChDFe` (chave de acesso) e
    `NProt` (protocolo de autorização) da resposta real via regex,
    fechando o gap de persistência que antes ficava vazio.
  - **Novo gap descoberto**: não existia em lugar nenhum do schema os
    dados cadastrais do emitente (CNPJ/IE/razão social/endereço),
    obrigatórios pra seção `[Emitente]`. Adicionados em
    `LOJA_CONFIGURACAO` (`ALTER TABLE` aplicado no MySQL local).
  - Simplificações conscientes documentadas no javadoc da classe: `nNF`
    usa o ID do cupom (não um contador sequencial real por série),
    `tpAmb` fixo em Homologação (2), `uCom` fixo em "UN".
- [x] **ACBr Monitor instalado e testado contra o código real (2026-08-23)**
      — usuário instalou ACBrMonitorPLUS DEMO 1.4.0.482 localmente
      (TCP/IP porta 3434). Validação em duas etapas:
  - Testes manuais via socket cru (PowerShell) confirmaram o protocolo:
    **banner de boas-vindas ao conectar** (bug real encontrado — o
    `AcbrMonitorClient` não descartava esse banner antes de mandar o
    comando, e acabava lendo o banner como se fosse a resposta; corrigido),
    terminador `CRLF.CRLF`, resposta terminada em ETX, formato
    `OK`/`ERRO: mensagem`, objeto válido é `NFE` (não `NFCe`).
  - Harness standalone (`javac`/`java` direto, sem Spring) exercitou o
    código de produção real (`AcbrComandoFiscalBuilder`/`AcbrMonitorClient`)
    contra a instância — revelou e corrigiu **dois bugs reais**:
    (1) helper `chave()` usava `valor == null` pra decidir entre "seção"
    e "chave vazia", corrompendo o INI quando um campo opcional legítimo
    (ex: `Fone`, `Complemento`) vinha nulo — separado em `secao()`/`chave()`
    sem ambiguidade; (2) `dEmi` em ISO 8601 (`yyyy-MM-dd'T'HH:mm:ss`) foi
    **rejeitado** pelo parser Delphi do ACBr — trocado por
    `dd/MM/yyyy HH:mm:ss` (confirmado aceito).
  - **Resultado**: com essas correções, o INI passou por TODA a validação
    de identificação/emitente/produto/ICMS/PIS/COFINS/pagamento, parando
    só no carregamento do certificado
    (`"CarregarCertificadoDeDadosPFX" não implementado em: TDFeSSLCryptClass`)
    — confirmado como problema **conhecido da comunidade ACBr** (config de
    biblioteca SSL/criptografia no ACBr Monitor, não bug nosso). Ainda não
    resolvido — próximo passo é o usuário ajustar a biblioteca SSL
    (WinCrypt/OpenSSL) na configuração do ACBr Monitor.
  - Também descoberto e corrigido: schema não tinha dados cadastrais do
    emitente (`ALTER TABLE LOJA_CONFIGURACAO` — CNPJ/IE/razão social/
    endereço/CRT), essenciais pra seção `[Emitente]` do INI.
- [x] `EmissaoFiscalService` — orquestra módulo principal → contingência →
      `PENDENTE_REPROCESSAMENTO`; nunca desfaz a venda já paga/fechada.
      Consumiu o TODO de `EncerramentoVendaController` (linha ~910).
- [x] Persistência de status fiscal (2026-08-22) — `ALTER TABLE
      PDV_VENDA_CABECALHO` aplicado no MySQL local + `PDV.md` atualizado:
      `STATUS_FISCAL` (P/E/N), `CHAVE_ACESSO_FISCAL`, `PROTOCOLO_AUTORIZACAO`,
      `MENSAGEM_FISCAL`. `EmissaoFiscalService` grava `STATUS_FISCAL` e
      `MENSAGEM_FISCAL` em todos os desfechos (emitido/pendente/não
      configurado). ⚠️ `CHAVE_ACESSO_FISCAL`/`PROTOCOLO_AUTORIZACAO` ainda
      NÃO são preenchidos — extrair da resposta do ACBr depende do formato
      de retorno, que segue não validado (mesma ressalva de
      `AcbrComandoFiscalBuilder`).
- [x] Job de reprocessamento — `ReprocessamentoFiscalService` (`@Scheduled`,
      intervalo configurável via
      `cactus.pdv.fiscal.reprocessamento.intervalo-ms`, padrão 5min) busca
      cupons `STATUS_FISCAL='P'` e tenta emitir de novo, isolando falha por
      cupom. `@EnableScheduling` habilitado em `PdvApplication`. Roda só
      enquanto o processo do PDV está aberto (app desktop, sem servidor
      separado) — retoma sozinho na próxima abertura.
- [x] **Cálculo tributário básico** (2026-08-22) — `CalculoTributarioService`
      aplica ICMS/PIS/COFINS/ISSQN já cadastrados no produto (`PRODUTO.TAXA_*`)
      sobre o valor do item, respeitando `PRODUTO.IAT` (arredondamento vs
      truncamento). Plugado em `VendaService` (insert, agrupamento, e
      agregação no cabeçalho ao finalizar). **Escopo deliberadamente
      limitado** — ver javadoc da classe: NÃO cobre ICMS-ST, DIFAL, redução
      de base, nem `VALOR_IMPOSTO_FEDERAL/ESTADUAL/MUNICIPAL` (depende de
      tabela IBPT externa, não modelada). Assume que as alíquotas no
      cadastro do produto já estão corretas — quem determina isso é
      responsabilidade do contador/fiscal, não do PDV. Recalculado também
      em `DescontoAcrescimoService.consolidarCamposDeItem` (único ponto
      onde `VALOR_TOTAL` do item muda por desconto/acréscimo/rateio) via
      `CalculoTributarioService.aplicarEm`, método público reaproveitado
      pelos dois services em vez de duplicar a lista de 9 campos em cada um.
- [x] Relatório Z real (2026-08-22) — `FechamentoMovimentoService` tinha um
      placeholder que assumia "100% das vendas em dinheiro"; agora
      reaproveita `ConferenciaCaixaService.calcularVendasPorForma`/
      `calcularSaldoEsperadoDinheiro` (breakdown real por forma de
      pagamento a partir de `PDV_TOTAL_TIPO_PAGAMENTO`, com fundo/
      suprimento/sangria/troco). Corrige também uma divergência latente:
      antes, Relatório Z e Conferência de Caixa podiam calcular dois
      valores diferentes de "saldo esperado em dinheiro" pro mesmo
      movimento — agora usam o mesmo cálculo.
- [x] Verificado (2026-08-22): `EmissaoFiscalService` não recalcula
      `HASH_REGISTRO` do cupom ao atualizar `STATUS_FISCAL`/`TIPO_OPERACAO`/
      `MENSAGEM_FISCAL` — confirmado que isso é correto e não é um bug: a
      fórmula do hash (`HashCalculator.hashDoCabecalho`) é intencionalmente
      restrita a id/data/hora/movimento/colaborador/valor/status, não inclui
      metadados operacionais de emissão. Trilha de item continua coberta
      por `PdvVendaDetalheHistorico`.
- [x] **Validação end-to-end concluída até o limite do que dá pra testar
      sem certificado pago (2026-08-23)**. Sequência completa de testes
      contra o ACBrMonitorPLUS demo real, corrigindo 4 bugs reais
      encontrados só ao testar (não visíveis só lendo documentação):
  1. Banner de boas-vindas não descartado (`AcbrMonitorClient`).
  2. `chave()`/`secao()` ambíguos por `null` corrompendo o INI
     (`AcbrComandoFiscalBuilder`).
  3. `dEmi` em ISO 8601 rejeitado pelo parser Delphi — trocado por
     `dd/MM/yyyy HH:mm:ss`.
  4. **CST vs CSOSN por regime tributário** — empresas Simples Nacional
     (CRT 1/2) precisam de `CSOSN` (de `PRODUTO.CSOSN`) em vez de `CST`
     no grupo ICMS; código antes só usava CST, causando rejeição de
     schema (`"N12a/CSOSN ... Nenhum valor informado"`). Corrigido com
     `ehSimplesNacional(loja)` decidindo qual campo usar.
  - Configuração de biblioteca SSL resolvida pelo usuário no ACBr Monitor
    (`libWinCrypt`/`cryWinCrypt`/`httpWinHttp`/`xsLibXml2`/`LT_TLSv1_2` —
    combinação oficial recomendada pela Base de Conhecimento do fórum
    ACBr pra Windows, sem DLL externa).
  - **Resultado final**: com certificado de teste autoassinado (gratuito,
    não-ICP-Brasil), o fluxo completo — TCP → comando → INI → assinatura
    → validação de schema XML — passou 100%, e o ACBr chegou a fazer a
    requisição HTTP real pro webservice de homologação da SEFAZ-SP
    (`homologacao.nfce.fazenda.sp.gov.br`), recebendo **403 Forbidden** —
    resultado esperado e correto: a SEFAZ exige certificado ICP-Brasil
    válido na camada TLS, o que um certificado autoassinado nunca vai
    satisfazer. **Este é o limite do que dá pra validar sem custo
    financeiro.**
- [x] Extração de `ChDFe`/`NProt` coberta por teste unitário (2026-08-23) —
      `EmissaoFiscalServiceTest` (primeiro teste automatizado do projeto;
      `spring-boot-starter-test` adicionado ao `pom.xml`). `extrair(...)`
      virou dois métodos estáticos package-private
      (`extrairChaveAcesso`/`extrairProtocoloAutorizacao`) só pra permitir
      teste direto sem subir contexto Spring. **Cobre só a lógica de
      regex contra textos sintéticos** (case-insensitive, espaços, erro
      sem os campos, truncamento em 44/30 chars) — não prova que é o
      formato real devolvido pela SEFAZ numa emissão de sucesso, que seria
      o item abaixo.
- [ ] **Falta** (exige certificado ICP-Brasil real, custo ~R$150-280/ano —
      decisão do usuário, não vou comprar): testar emissão de homologação
      de verdade, validar que `ChDFe`/`NProt` são extraídos corretamente
      de uma resposta de SUCESSO real da SEFAZ (só o caminho de erro foi
      exercitado contra uma instância de verdade até aqui — o teste acima
      valida a lógica, não o formato real).
- [ ] Testar módulos SAT/MFE (não implementados — só NFC-e tem o layout
      INI mapeado, ver javadoc de `AcbrComandoFiscalBuilder`).

## Fase 7 — Periféricos 🔜 groundwork implementado (2026-08-22)

Decisões travadas: TEF Hiperlink como prioridade 1, Toledo + Filizola nas
balanças (ver `CLAUDE.md`). Novas dependências: `jSerialComm` (porta
serial), `jackson-databind` (JSON — também usado pelo licenciamento
remoto).

- [x] `PdvConfiguracaoBalanca` (entidade/repositório) — mapeia
      `PDV_CONFIGURACAO_BALANCA`, que já existia no schema mas não tinha
      código. `ModeloBalanca` enum ORDINAL alinhado ao inteiro semeado
      (0=Nenhum...8=Magellan).
- [x] **Decodificador de código de barras com peso/valor embutido**
      (`BalancaCodigoDecoder`) — **alta confiança**: é lógica pura (sem
      I/O), decodifica o padrão EAN-13 "peso variável" brasileiro
      (prefixo 2 + código + peso/valor + dígito verificador), validado
      por checksum EAN-13 e por rastreamento manual de um exemplo
      completo. Plugado em `Pdv4Controller.addProduct` como fallback
      depois de GTIN e código-balança curto falharem, via novo
      `BalancaService` (resolve produto + calcula quantidade a partir do
      peso ou do valor da etiqueta).
- [x] Leitura serial AO VIVO (`BalancaSerialService`, jSerialComm) —
      **⚠️ não testada contra hardware real**. Implementa o comando ENQ
      genérico da família Toledo; protocolos de Filizola/Urano/outros
      ainda não implementados (ponto de extensão documentado no código).
      Não está plugada em nenhuma tela ainda (sem botão "consultar peso"
      na UI). **Bug corrigido (2026-08-23, achado em revisão de código,
      sem hardware pra confirmar em execução real)**: `abrirPorta` lia
      `PDV_CONFIGURACAO_BALANCA.HAND_SHAKE` (0=Nenhum/1=XON_XOFF/
      2=RTS_CTS/3=DTR_DSR) mas nunca aplicava esse valor na porta serial
      — configurava baud/dataBits/stopBits/parity e ignorava o
      handshake, o que travaria a leitura (timeout) em qualquer balança
      cadastrada com controle de fluxo por hardware ou software.
      Adicionado `traduzirHandShake` + `porta.setFlowControl(...)`.
  - [x] **Plugado na tela de venda, 100% por teclado (2026-08-23, 3
    iterações até fechar)** — cobre os dois cenários de balança lado a
    lado (ver `CLAUDE.md`): etiqueta pré-impressa (já existia) e pesagem
    ao vivo (produto sem etiqueta, ex: bananas soltas). **Desenho final**:
    não existe botão nem tela dedicados — pesar é uma CONSEQUÊNCIA de
    resolver um produto vendido por peso, não uma ação separada:
    - Bipar/digitar um código de balança (se o produto tiver um
      cadastrado) e apertar ENTER em `tfCampoBusca`: `Pdv4Controller.addProduct`
      resolve o produto e, via `adicionarProdutoResolvido`, pesa
      automaticamente se `BalancaService.vendidoPorPeso` for verdadeiro —
      sem pedir quantidade manual.
    - Produto SEM código nenhum (o caso real testado — "Banana Nanica"/
      "Patinho Bovino" no cadastro de demonstração, `GTIN` e
      `CODIGO_BALANCA` nulos): F11 abre a busca por nome
      (`Pdv4Controller.abrirPesquisaProduto`/`StageManager.showPesquisarProdutos`),
      digitar o nome + ENTER já seleciona o primeiro resultado (sem
      precisar de seta), e se o produto escolhido é vendido por peso,
      `Pdv4Controller` pesa direto (resolve pelo **ID** do
      `PesquisarProdutoDTO`, sem precisar de código nenhum) em vez de só
      preencher o campo de código.
    - `BalancaService.lerPesoAoVivo` lê a balança e o item entra pelo
      mesmo `adicionarProdutoVenda(prod, qtde)` já usado pela etiqueta.
    - **Duas correções em cima da primeira versão, ambas por feedback
      direto do usuário testando**: (1) a 1ª versão exigia um código já
      digitado antes de poder pesar — travava por completo o caso sem
      código nenhum, que é justamente o cenário que a feature deveria
      cobrir; corrigido abrindo a busca por nome quando o campo está
      vazio. (2) a 2ª versão resolvia isso com um **botão dedicado**
      ("Pesar", ao lado da quantidade) — rejeitado: "um PDV não pode
      depender de mouse". Removido o botão (e a tela/`modo pesagem`
      separados que vieram junto) e integrado direto no fluxo de teclado
      que já existia (código+ENTER, F11+nome+ENTER) — a decisão "pesar ou
      não" agora é automática, baseada só em `vendidoPorPeso`, sem
      nenhuma ação de UI nova pro operador aprender.
    Coberto por `ProdutoServiceTest` (reproduz o cadastro real da Banana
    Nanica sem GTIN/código de balança, junto com um produto normal na
    mesma busca).
  - [x] **Gap fechado**: `ProdutoUnidade` virou entidade JPA de verdade
    (`id`/`sigla`/`descricao`/`podeFracionar`, mapeando
    `PRODUTO_UNIDADE.PODE_FRACIONAR` via `SimNao`, seguindo a convenção do
    projeto de enum pra flag `CHAR(1)`) + `ProdutoUnidadeRepository`.
    `Produto.ID_PRODUTO_UNIDADE` continua `Long` cru (consistente com o
    resto daquela entidade, que é toda flat sem `@ManyToOne`) —
    `BalancaService.vendidoPorPeso(Produto)` faz a consulta pelo ID e
    decide se o produto pode ser pesado (testado, `BalancaServiceTest`).
  - [x] **Bug real corrigido ao testar (2026-08-23): produto vendido por
    LITRO travava tentando ler a balança.** `vendidoPorPeso` usava
    `ProdutoUnidade.podeSerFracionado()` (`PODE_FRACIONAR='S'`), que é
    verdadeiro pra KG **e também LT/GR/ML** — qualquer produto vendido
    por litro (ex: óleo a granel) era tratado como "produto de balança" e
    o PDV tentava ler peso físico, caindo no erro "balança não
    encontrada" mesmo pra um produto que nunca deveria pesar nada.
    **Causa raiz**: "fracionável" (admite quantidade decimal) e "pesável
    numa balança" (é unidade de massa) são perguntas diferentes — LT/ML
    são fracionáveis mas ninguém põe um litro de óleo numa balança de
    checkout, a quantidade é sempre digitada. Corrigido com
    `ProdutoUnidade.ehUnidadeDePeso()`, novo método que checa a SIGLA
    (KG/GR — as únicas unidades de massa nos dados semeados) em vez do
    flag de fracionamento; `podeSerFracionado()` continua existindo (é
    um flag legítimo, só não é o que decide isso). Os dois pontos que
    usavam o critério errado (`BalancaService.vendidoPorPeso` e
    `ProdutoService.paraDto`) foram corrigidos juntos. Coberto por testes
    novos em `BalancaServiceTest`/`ProdutoServiceTest` (KG/GR → true,
    LT/ML/UN → false).
  - [x] **Testado o que dá pra testar sem hardware** — `BalancaServiceTest`
    (`vendidoPorPeso`/`lerPesoAoVivo`, com `BalancaSerialService` mockado).
    Continua sujeito à mesma ressalva de sempre: comando ENQ genérico
    Toledo em si, **não testado contra balança física** — só dá pra
    validar de verdade com o hardware na mão.
  - [x] **Fallback de peso manual com autorização gerencial (2026-08-23,
    pedido do usuário — precisa testar o fluxo sem ter balança física
    ainda)**. Quando `lerPesoAoVivo` não consegue ler (sem hardware,
    balança desligada, cabo solto, porta errada — qualquer motivo),
    `Pdv4Controller.pesoManualComAutorizacao` oferece digitar o peso na
    mão, **sempre** atrás de autorização de gerente/supervisor (mesmo
    padrão de alçada de sangria/desconto/devolução — sem essa trava,
    qualquer operador poderia subfaturar um produto pesado digitando um
    peso menor que o real). Loga quem autorizou + peso + produto
    (`LOGGER.warn`, mesmo nível de sangria/desconto). **Não é só um hack
    de teste** — cobre também o caso real de balança quebrada/sem cabo no
    meio do expediente, quando a loja não pode simplesmente parar de
    vender produto pesado.
- [x] **Tela de pesquisa de produto padronizada (2026-08-23, pedido do
  usuário)** — `PesquisarProdutos.fxml`/`PesquisaProdutoController` (popup
  F11) redesenhada com o mesmo visual de `ConsultaProduto.fxml` (header
  azul, busca com ícone, tabela escura — reaproveita as classes
  `cp-*`/`cc2-*` de `consulta-produto.css` em vez de manter CSS próprio
  divergente). **3 bugs reais corrigidos**, todos ligados a "cobrir todas
  as possibilidades" (produto com/sem GTIN, vendido por peso ou não):
  1. A busca-enquanto-digita (`pesquisarProduto`) e a carga inicial
     (`initialize`) tinham lógicas DIFERENTES e inconsistentes pra decidir
     o código de volta pro PDV — a busca usava só `getGtin()` (sempre
     `null` pra produto vendido por peso!), então qualquer produto sem
     etiqueta virava inselecionável assim que o operador digitava
     qualquer letra pra filtrar. Unificado num único método,
     `ProdutoService.paraPesquisa`, usado tanto na carga inicial quanto
     na busca.
  2. `prod.getProdutoUnidade() == 2` — número mágico (2 = KG, descoberto
     consultando a tabela `PRODUTO_UNIDADE` semeada) E risco de
     `NullPointerException` (unboxing de `Long` nulo) pra qualquer produto
     sem unidade cadastrada. Trocado por
     `BalancaService`-style lookup via `ProdutoUnidadeRepository` +
     `PODE_FRACIONAR`, cobrindo também LT/GR/ML (não só KG).
  3. Produto sem GTIN E sem código de balança virava um código vazio
     (`""`) selecionável — agora a linha só fica desabilitada quando
     REALMENTE não há como adicionar o produto (sem código E não vendido
     por peso); produto sem código mas vendido por peso (a etapa 2 desse
     mesmo trabalho, ver acima) continua selecionável — quem decide o
     que fazer é `Pdv4Controller`, não a tela de pesquisa.
  Tabela agora mostra UNIDADE e PREÇO além de código/descrição (visão de
  "com peso, sem peso, etc" pedida), e os botões Pesquisar/Cancelar do
  layout antigo (que existiam no FXML mas não tinham `onAction` — não
  faziam nada) viraram um único botão "Fechar" de verdade. **100% por
  teclado**: digitar + ENTER seleciona o primeiro resultado direto (sem
  precisar de seta pra baixo) — ajuste feito junto da remoção do botão
  "Pesar" (ver item de balança acima), depois do feedback de que um PDV
  não pode depender de mouse.
- [x] Impressão térmica ESC/POS + gaveta de dinheiro (`EscPosBuilder` +
      `ImpressaoService`, via `javax.print` — sem dependência nova) —
      comandos ESC/POS em si têm alta confiança (padrão universal); a
      variável é se o driver da impressora Windows aceita RAW pass-through
      nesta máquina, **não testado contra impressora física**. Nova coluna
      `PDV_CONFIGURACAO.NOME_IMPRESSORA_CUPOM` (aplicada no MySQL local)
      + mapeamento de `GAVETA_SINAL_INVERTIDO`/`GAVETA_UTILIZACAO` (já
      existiam no schema, sem entidade até agora). Plugado no
      `EncerramentoVendaController` — imprime automaticamente ao
      finalizar, sem bloquear a venda se falhar.
- [x] `TefHiperlinkClient` — **peça de menor confiança da fase**: TEF
      Hiperlink não é um protocolo único (PayGo/SiTef/adquirentes
      próprias divergem). Arquitetura pronta (HTTP client, timeout,
      resultado tipado), contrato de payload é uma proposta não validada.
      Nova coluna `PDV_CONFIGURACAO.TEF_HIPERLINK_URL` (aplicada no MySQL
      local). **Não plugado em nenhuma tela** — falta decidir qual
      solução TEF a loja vai usar de verdade antes de integrar na tela de
      pagamento.
  - ⚠️ **Pesquisa feita (2026-08-23) — achado que provavelmente exige
    redesenho, não só validação de payload.** Investigando SiTef (sugestão
    do usuário) contra o que já usamos de referência (ACBr): o kit de
    integração OFICIAL tanto do SiTef (`CliSiTef.dll`, funções
    `ConfiguraIntSiTefInterativo`/`IniciaFuncaoSiTefInterativo`/
    `ContinuaFuncaoSiTefInterativo`/`FinalizaFuncaoSiTefInterativo`) quanto
    do Pay&Go Web ("Kit de Integração", também DLL Windows dedicada) é uma
    **DLL nativa**, não uma API HTTP/REST local como o `TefHiperlinkClient`
    atual assume. O próprio `ACBrTEFD` (componente irmão do
    `AcbrMonitorClient`/`ACBrMonitor` já usado no fiscal) integra com SiTef
    chamando essa DLL diretamente — não existe um "monitor TEF" via socket
    TCP equivalente ao que já validamos pro fiscal. Os comandos
    `ECF.PreparaTEF`/`ECF.EfetuaPagamento` do próprio `ACBrMonitor` que
    pareciam promissores no início da pesquisa são do módulo **ECF**
    (impressora fiscal antiga), não se aplicam ao nosso caso (NFC-e via
    `ACBrNFe`, sem ECF).
  - Consequência prática: integrar de verdade com SiTef ou PayGo
    provavelmente exige **JNA** (Java Native Access, chamada de DLL
    Win32 a partir do Java) em vez do `HttpClient` atual — mudança de
    arquitetura do cliente, não só de payload/URL.
  - Existe uma variante de terceiro (revenda NTK/ControlPay, projeto
    `github.com/autogeral/PayGoWeb`, em Java) que parece expor algo mais
    parecido com HTTP — não é o Pay&Go oficial, confiança baixa, não
    aprofundado.
  - **Bloqueio real**: documentação técnica completa de qualquer uma das
    duas opções (SiTef ou PayGo) fica atrás de cadastro/homologação
    comercial — Software Express pro SiTef, `devpaygo@setis.com.br` pro
    PayGo. Mesma dinâmica do certificado ICP-Brasil da fase 6: preciso de
    um passo comercial do usuário (cadastro como desenvolvedor de
    automação comercial, possivelmente com custo/prazo de homologação)
    antes de validar o protocolo de verdade e reescrever o cliente.
  - **Decisão pendente do usuário**: (1) confirmar SiTef ou avaliar PayGo
    mesmo com a DLL sendo o caminho oficial dos dois; (2) iniciar o
    cadastro de desenvolvedor com a empresa escolhida pra obter
    documentação/DLL/sandbox reais; só então faz sentido eu reescrever
    `TefHiperlinkClient` (provavelmente virando um cliente JNA, não HTTP).
- [x] **Tela de configuração de periféricos** (2026-08-23) —
      `ConfiguracaoPeriferico.fxml`/`Controller` + `ConfiguracaoPerifericoService`.
      Uma tela só com 3 seções (Balança/Impressora+Gaveta/TEF), editando
      `PdvConfiguracao` + `PdvConfiguracaoBalanca` numa transação.
      Combo de impressora é populado com as impressoras reais instaladas
      no Windows (`PrintServiceLookup`) — evita erro de digitação no nome.
      Acessível via Menu Principal → novo item `CONFIGURACOES` (`C`),
      **restrito a Gerente** (só `NivelAutorizacao.G`, diferente dos
      outros itens de sistema que aceitam G/S/O).

## Fase 8 — Diferenciais e retaguarda ⏳

- [x] **Bug corrigido (2026-08-22): cliente da venda de balcão nunca era
      persistido.** `Pdv4Controller` já tinha toda a UI de seleção de
      cliente (F-cliente → `abrirPesquisaCliente()` → `clienteAtual`,
      labels de nome/CPF na tela) e `ConsultaCupomController` já lia
      `cupom.getCliente()` esperando que estivesse preenchido — mas
      `PdvVendaCabecalho.setCliente(...)` nunca era chamado em lugar
      nenhum do fluxo de venda. O cliente selecionado ficava só em memória
      na UI e se perdia ao finalizar a venda (cupom salvo sempre com
      `ID_CLIENTE`/`NOME_CLIENTE`/`CPF_CNPJ_CLIENTE` nulos). Corrigido com
      `VendaService.atualizarCliente(cupom, cliente)`, chamado tanto ao
      selecionar cliente com cupom já aberto quanto ao criar o cupom com
      cliente pré-selecionado. Isso também **desbloqueia** fidelidade e
      fiado abaixo, que dependiam disso.
- [ ] JWT/OAuth2 via Spring Security substituindo o uso isolado de
      `BCryptPasswordEncoder` (pedido explícito do `CLAUDE.md`, seção
      "Segurança do usuário"). ⚠️ Não há nenhum endpoint HTTP no projeto
      hoje (sem `spring-boot-starter-web`, sem `@RestController`) — o login
      atual é local (BCrypt contra o banco), adequado pra um app desktop.
      Implementar JWT/OAuth2 sem uma superfície HTTP real pra proteger
      seria especulativo; falta decidir **o que** vai expor API primeiro
      (o próprio PDV para o Cactus ERP consumir? um endpoint local pro
      TEF/balança?) antes de desenhar a autenticação.
- [x] **Fidelidade** (2026-08-22) — `FidelidadeService` avalia sob demanda
      (sem tabela de acúmulo/pontos — conta/soma `PDV_VENDA_CABECALHO`
      finalizadas do cliente) contra `CLIENTE.FIDELIDADE_QUANTIDADE`/
      `_VALOR`. Aviso não-bloqueante (`Alert` INFORMATION) no
      `EncerramentoVendaController` ao finalizar venda com cliente que
      atingiu a meta. Limitação conhecida: não há campo de "última vez
      que atingiu a meta", então o aviso repete a cada venda enquanto o
      cliente continuar acima do limiar — resetar a meta é decisão de
      produto ainda não modelada.
- [x] **Fiado** (2026-08-22) — nova tabela `CLIENTE_FIADO_LANCAMENTO`
      (livro-razão, aplicada no MySQL local, mesmo padrão do
      `ESTOQUE_MOVIMENTO`) + `FiadoService`. Identifica venda fiado pelo
      `PDV_TIPO_PAGAMENTO.CODIGO = '010'` (Crediário Loja — o tipo semeado
      mais próximo semanticamente). Plugado em `VendaService.finalizarVenda`:
      valida cliente identificado + limite (`FIADO_VALOR_TETO`, fail-open
      se não configurado) ANTES de gravar qualquer pagamento; registra o
      lançamento DEPOIS de finalizar. Ambos na mesma transação da venda
      (ao contrário de fiscal/impressão, que são deliberadamente
      desacoplados).
- [x] **Devolução/troca pós-fechamento** (2026-08-22) — nova tabela
      `PDV_DEVOLUCAO` (aplicada no MySQL local) + `DevolucaoService`.
      Sempre exige autorização gerencial (sem alçada por valor). Reaproveita
      `EstoqueMovimentoService` (`TipoMovimentoEstoque.D`) pra reentrada de
      estoque. **Cobre só o lado operacional**: não emite documento fiscal
      de devolução (depende do ACBr, não validado) e não decide COMO o
      dinheiro volta pro cliente (dinheiro da gaveta, crédito, estorno de
      cartão — decisão operacional da loja).
- [x] **Tela de devolução** (2026-08-23) — `Devolucao.fxml`/`Controller`,
      modal reaproveitando o padrão visual de Sangria/Suprimento
      (`operacao-caixa.css`). Acessada pela tela de Consulta de Cupom
      (F12 → Consultar Cupom): botão "Devolver" por item, habilitado só
      quando o cupom está FINALIZADO e ainda há quantidade disponível
      (`DevolucaoService.quantidadeDisponivelParaDevolucao`). Pede
      motivo + autorização gerencial antes de confirmar.
- [x] Bug corrigido (2026-08-22): cliente da venda de balcão nunca era
      persistido. `Pdv4Controller` já tinha toda a UI de seleção de
      cliente (F-cliente → `abrirPesquisaCliente()` → `clienteAtual`,
      labels de nome/CPF na tela) e `ConsultaCupomController` já lia
      `cupom.getCliente()` esperando que estivesse preenchido — mas
      `PdvVendaCabecalho.setCliente(...)` nunca era chamado em lugar
      nenhum do fluxo de venda. Corrigido com
      `VendaService.atualizarCliente(cupom, cliente)`. Pré-requisito de
      fidelidade e fiado acima.
- [ ] JWT/OAuth2 via Spring Security — **deliberadamente não implementado**
      nesta rodada, apesar do pedido explícito no `CLAUDE.md`. Não há
      nenhum endpoint HTTP no projeto (sem `spring-boot-starter-web`, sem
      `@RestController`); implementar JWT/OAuth2 sem uma superfície real
      pra proteger seria infraestrutura especulativa. O que existe hoje na
      direção de "auth moderna": `RetaguardaLicencaClient` e
      `TefHiperlinkClient` já usam Bearer token / HTTP puro pra chamadas
      OUTBOUND. Falta decidir o que o PDV vai EXPOR via HTTP (se algo)
      antes de desenhar autenticação de servidor.
- [x] Marketing na tela (2026-08-23) — colunas `CAMINHO_IMAGENS_MARKETING`/
      `MARKETING_ATIVO` já existiam no schema desde antes da fase 8, sem
      nenhum código usando-as; agora mapeadas em `PdvConfiguracao` +
      `MarketingService` (lista imagens da pasta configurada, só quando
      `MARKETING_ATIVO='S'`, nunca lança exceção — testado com
      `@TempDir`, `MarketingServiceTest`). Plugado como slideshow de fundo
      na `TelaBloqueio` (idle da loja — F12→Bloquear), atrás do card de
      senha, trocando de imagem a cada 8s (`Timeline`, mesmo padrão do
      relógio já existente na tela); sem imagens configuradas, a tela
      continua exatamente como antes (fundo em gradiente). Configuração
      pela UI: nova seção "Marketing" na tela
      `ConfiguracaoPeriferico`/`ConfiguracaoPerifericoController`
      (checkbox ativo/inativo + campo de pasta), sem precisar editar o
      banco direto. **Escopo deliberadamente simples**: sem agendamento
      por dia/hora, sem métricas de exibição, sem upload de imagem pela
      UI (pasta preenchida manualmente pelo lojista/suporte) — nenhum
      desses foi pedido e adicionar agora seria especulativo.
- [x] Autorização por papel centralizada (2026-08-23) — dividido em duas
      partes ao investigar, porque eram dois problemas diferentes com o
      mesmo nome:
  - **Regra de negócio** ("quem conta como gerente/supervisor"): já estava
    centralizada em `LoginService.autenticarGerenteSupervisor` — cada
    service (sangria, desconto, devolução, fechamento) só faz um guard
    `gerenteAutorizador == null` local, com mensagem de erro própria por
    contexto (obrigatório sempre vs. só acima de um limite). Isso é
    validação de precondição normal por service, não duplicação real —
    forçar num helper genérico trocaria 3 linhas claras por indireção sem
    ganho. **Decisão: não mexer aqui.**
  - **UI do diálogo de autorização**: essa sim era duplicação real —
    9 controllers (`MenuPrincipalController`, `Pdv4Controller`,
    `RelatorioZController`, `OperacaoCaixaController`,
    `DescontoAcrescimoController`, `DevolucaoController`,
    `RecuperarCupomController`, `TelaBloqueioController`, e
    `LoginController` com uma variante) tinham cada um seu próprio método
    privado de ~35 linhas construindo o mesmo `Dialog<PdvOperador>`
    (login + senha + chamada pro `LoginService`). Extraído pra
    `config/util/AutorizacaoGerencialDialog` (8 dos 9 controllers
    migrados — `LoginController` manteve o layout próprio via
    `VBoxHelper`, por ser a tela de primeira impressão e não valer a pena
    arriscar mudar a aparência sem necessidade).
- [ ] Integração com retaguarda Cactus ERP (API/carga/mensageria/tópicos)
      — não iniciado; o Cactus ERP em si não existe ainda como módulo.

### Cancelamento de venda finalizada ✅ (2026-10-25)
`CancelamentoVendaService` + botão/F8 na Consulta de Cupom: venda `F` com turno aberto, gerente + justificativa (15-255),
NFC-e cancelada na SEFAZ via `NFE.CancelarNFe` dentro do prazo (padrão 30 min, CStat conferido), reentrada de estoque `D`
do que não foi devolvido. SAT/MF-e não suportado. Testado com ACBr falso local, nunca o real. Detalhe:
`FASE6_SINCRONIZACAO_PDV.md` (raiz), seção 15.

### Sincronização com o ERP — fatia 1 (pull) ✅ (2026-10-25)
`SincronizacaoPullService` + `ErpSincronizacaoClient` + `ImportadorCadastroErp`: cadastros do ERP (produtos com
faixas, clientes, formas de pagamento, operadores, configuração da loja) gravados com vínculo `ID_ERP`, cursor
do servidor em `SINCRONIZACAO_CURSOR`. Desligado por padrão (`cactus.pdv.sync.habilitado`). Validado contra o ERP
real. Falta a fatia 2 (envio). Detalhe: `FASE6_SINCRONIZACAO_PDV.md` (raiz), seção 16.

### Sincronização com o ERP — fatia 2 (envio) ✅ (2026-10-25)
`SincronizacaoEnvioService` + `MontadorPayloadErp`: outbox local `SINCRONIZACAO_ENVIO` alimentada por um coletor que
lê as tabelas de operação (venda, devolução, cancelamento, caixa, fiado, estoque, conferência) a partir de
`cactus.pdv.sync.envio.a-partir-de`; envio em lotes por tipo, ids traduzidos pelo `ID_ERP`, bloqueio com motivo
quando falta vínculo. Validado ponta a ponta contra o ERP real. Detalhe: `FASE6_SINCRONIZACAO_PDV.md` (raiz), seção 17.

### Tela de sincronização com o ERP ✅ (2026-10-25)
F12 → Sincronização (gerente/supervisor): situação do pull, fila de envio com bloqueados/rejeitados e motivo,
reenviar (F6/F7) e sincronizar agora (F5, em thread de fundo). Detalhe: `FASE6_SINCRONIZACAO_PDV.md` (raiz), seção 19.

## Decisões em aberto

- Formato exato do payload/endpoint de licenciamento no Cactus ERP —
  `RetaguardaLicencaClient` assume um contrato provisório (documentado na
  própria classe), a confirmar quando o endpoint existir.
- Qual solução TEF a loja vai usar de fato (PayGo, SiTef, ou integração
  direta com uma adquirente) — `TefHiperlinkClient` assume um contrato
  provisório, não plugado em tela nenhuma até essa decisão.
- Se `EstoqueMovimento` deve gerar também baixa automática em sangria/
  suprimento (não deveria — são só movimentos financeiros, não de produto)
  — confirmar antes de implementar caso surja dúvida.
- Se vale criar telas FXML de configuração para balança/impressora/TEF ou
  se a configuração via banco direto é aceitável por enquanto.

## UI — tela principal (Pdv4), 2026-12-19
- [x] **Grid de itens na paleta da marca**: cabeçalho verde-claro (#E8F1EA, texto FOREST), zebra sutil, seleção
  verde (#CDEBD8), colunas QTD/VLR UNIT/TOTAL alinhadas à direita (`pdv-col-num`), sem divisórias verticais.
  O Modena agora é fixado em `.pdv-tabela` (`-fx-base`, `-fx-control-inner-background`, `-fx-selection-bar`, linhas
  `:empty`/`:filled:selected`), para a grid nunca herdar tema escuro. A causa exata da grid preta no PDV real não foi
  reproduzida no harness (ver nota abaixo); a correção é defensiva + redesenho completo da grid (o cabeçalho escuro
  #3F423F e o rodapé quase preto eram o que dava o aspecto "preto").
- [x] **Rodapé responsivo**: `GridPane` com colunas que crescem por igual (hgrow), espaçadores entre grupos
  (VENDA / CLIENTE-ITEM / CAIXA), FINALIZAR com largura própria (104–170) e **mesma altura** dos demais (antes 84 px
  × 190 px). Hierarquia: primário verde (F7), secundários neutros, cancelar em tom avermelhado claro, Menu vazado.
  Faixas de largura (`PdvResponsivo`, classes `pdv-compacto` <1240 e `pdv-amplo` ≥1700 na raiz) escalam fonte/altura.
  Atalhos de teclado e `onAction` inalterados.
- Validação visual: `Pdv4TelaPrincipalVisualTest` (`-Dtelas.saida=<pasta> [-Dtelas.itens=N]`) captura 1366×768,
  1280×1024, 1920×1080 e 1100×700 com itens (varejo, atacado, cancelado, selecionado). Usa cell/row factories
  replicadas do controller (sem Spring/banco).

## Performance da tela de pesquisa de produtos (F11), 2026-12-19
Medido no schema de teste `cactus_pdv_e2e` com **150.000 produtos sintéticos** (10% por peso/sem GTIN, 2% inativos;
removidos ao final), MySQL 8.0.22 local, `PesquisaProdutoPerfIT` (manual: `PDV_PERF=1` + `DB_PASSWORD`).
- **Causas raiz**: (1) abrir a tela fazia `produtoRepository.findAll()` (entidade de ~35 colunas × todos os produtos);
  (2) **N+1**: um `findById` de `ProdutoUnidade` por linha (~17–27 ms cada, fora de transação); (3) `LIKE '%x%'` com
  `LOWER()` sem limite; (4) tudo na thread da UI a cada tecla; (5) `PRODUTO` sem índice em GTIN/CODIGO_BALANCA/nome
  (inclusive a leitura de código no caixa varria a tabela).
- **ANTES** (algoritmo antigo, 150k): `findAll` = 3,2–6,6 s só para carregar (heap ~340 MB); mapear com N+1 =
  **33–54 s para 2.000 linhas** (→ ~40–60 min para 150k; não foi esperado até o fim, extrapolado). Cada tecla repetia isso.
- **DEPOIS**: abrir tela (50 linhas) **4 ms**, 1 query · "arroz" 86 ms (FULLTEXT, 50 linhas) · "arroz premium 1" 34 ms ·
  GTIN/código 5 ms · caixa `buscarPorCodigo(gtin)` 5 ms e balança 4 ms (antes full scan) · busca sem resultado (cai no
  `LIKE '%x%'` com LIMIT, scan completo) ~305 ms, só em background.
- **O que mudou**: `V8__produto_indices_pesquisa.sql` (índices GTIN, CODIGO_BALANCA, CODIGO_INTERNO e FULLTEXT
  NOME/DESCRICAO/DESCRICAO_PDV, idempotente); `PesquisaProdutoRepository` (projeção leve numa query, LIMIT 51; dígitos →
  índices B-tree; texto → FULLTEXT por prefixo de palavra; senão LIKE com LIMIT; sigla da unidade em subselect escalar
  porque o LEFT JOIN levava o otimizador a varrer a tabela); `ProdutoService.pesquisar` (limite 50 + "refine a busca");
  `PesquisaProdutoController` com debounce 250 ms, consulta em thread virtual, descarte de respostas velhas e ENTER
  resolvendo a consulta pendente na hora (ENTER seleciona o primeiro resultado continua valendo).
- **Testes**: `PesquisaProdutoRepositoryIT` (limite, nº de SELECTs sem N+1, código GTIN→balança→null, peso/litro,
  inativo, caracteres especiais, índices), `PesquisaProdutoRepositoryTest`, `ProdutoServiceTest`.
- **Não medido**: a UI JavaFX real (sem janela/Monocle neste ambiente) — o ganho de abertura vem de a janela não
  esperar mais a consulta e da consulta ter ido de minutos a ms; o debounce/threading só foi validado por revisão.
- **Consulta de produto (F12)** (2026-12-19): `ConsultaProdutoController` agora usa `ProdutoService.consultar` (código exato →
  balança → mesma busca indexada/limitada da F11, entidades carregadas em UMA `findAllById`), debounce 250 ms, thread virtual e
  descarte de resposta velha. Testes em `ProdutoServiceTest`. Não medida na UI real.
- **Pendente (BACKLOG)**: semântica de busca por palavra (prefixo) difere do LIKE antigo só quando há resultado FULLTEXT
  parcial (ex.: "arroz 5" não acha "Arroz 5 kg" se houver "5kg" noutro produto).

## Passada de design/UX da tela principal, 2026-12-19
Avaliada por capturas (1366×768, 1280×1024, 1920×1080, 1100×700). Estrutura/hierarquia já boas (cabeçalho azul da marca,
card TOTAL A PAGAR dominante, FINALIZAR verde como único primário, grid clara). Ajustes só em CSS (`pdv-frente-caixa.css`,
bloco final), sem tocar em atalhos/lógica:
- **Contraste AA**: rótulos do cabeçalho (branco 70% → 92%, ~3,9:1 → >5:1); contagens Itens/Unidades (#9a9a9a, 2,8:1 → #5C6670);
  "de R$" no atacado (#8A7A2E → #5E4F08) e economia (#14562F) sobre o verde de seleção; rótulos de grupo do rodapé.
- **Leitura a distância**: grid 15→16 px, campos de código/quantidade 18 px, cabeçalho/atalhos 1 ponto maior.
- **Campo de código**: fonte de interface (Segoe UI) em vez de monoespaçada — o placeholder deixou de parecer terminal; prompt #5F6B7A.
- **Não feito / sugestões**: Subtotal+Itens+Unidades repetem o card TOTAL (candidato a enxugar); coluna direita fica vazia em
  telas altas (poderia mostrar último item/atalhos); telas de login, abertura de caixa e F11 **não** foram reavaliadas nesta passada.
- **Não validado**: janela JavaFX real (apenas capturas offscreen do harness `Pdv4TelaPrincipalVisualTest`); avisos de CSS
  pré-existentes em CactusPdv.css (`-fx-box-shadow`, `-fx-font-weight`) continuam.

## Auditoria contra PDVs de mercado e sincronização, 2026-12-19
Existe (verificado no código): cancelamento com motivo/justificativa (`CancelamentoVendaService`), desconto/acréscimo com
alçada gerencial, sangria/suprimento (`OperacaoCaixaService`), devolução/troca (`DevolucaoService`), recuperar cupom
(`RecuperarCupomController`), reimpressão de comprovante TEF, múltiplos pagamentos, CPF na nota (`CpfNaNotaDialog`),
conferência de caixa e Relatório Z, balança etiquetada + pesagem ao vivo, consulta de preço (F12), contingência fiscal
principal→backup com reprocessamento, fila de envio ao ERP com reenvio (`SincronizacaoEnvioService`, até 5 tentativas).
Falta/não verificado: **fechamento cego** (a tela de conferência mostra o esperado; exige mudança de FXML — fora do meu escopo),
reimpressão de cupom de venda comum (só TEF confirmada), retomada de venda após queda de energia (existe recuperar cupom,
não testada em cenário de queda), contingência offline com fila de NFC-e testada contra SEFAZ real (depende de certificado).
Nenhum desses itens novos foi implementado nesta rodada.

### Fechamento da auditoria (2026-12-20)
- **Fechamento cego** (feito): `ConferenciaCega` + `ConferenciaCaixaController`/`ConferenciaCaixa.fxml`. Padrão ligado
  (`cactus.pdv.conferencia.cega=true`, por instalação/loja — não por operador). Esperado e divergência mascarados (sem cor);
  1º F2 trava a contagem e revela, 2º F2 grava, F3 recomeça oculto. Teste unitário `ConferenciaCegaTest`. Não validado na
  janela real (só lógica testada).
- **Reimpressão 2ª via** (feito): `ReimpressaoCupomService` + menu "Reimprimir". Campo vazio = última venda do movimento
  (operador); número = qualquer venda finalizada, exige gerente/supervisor. Auditoria em `PDV_REIMPRESSAO` (migration V9:
  quem, autorizador, venda, via nº). Papel sai marcado "2A VIA", sem abrir gaveta. Teste `ReimpressaoCupomServiceTest`
  (mocks). Impressão **não testada em impressora física**.
- **Retomada após queda** (já existia: cupom A é persistido item a item e `RecuperarCupomController` oferece retomar);
  novo `RetomadaVendaIT` (schema `cactus_pdv_e2e`) prova: queda simulada → cupom/itens/total recuperados → continua
  vendendo → finaliza.
- **Medição de desempenho**: `MedicaoDesempenho` (marcas de startup sempre no log `desempenho`; `-Dcactus.pdv.medicao=true`
  liga vigia da thread de UI e resumo de heap/threads; `-Dcactus.pdv.medicao.sair-apos=N` encerra sozinho).
  Medido (e2e, `javafx:run`, máquina com ~12 serviços do ERP + builds de outros agentes competindo por CPU/MySQL, então
  **os tempos oscilam muito**): contexto Spring pronto 50–70 s, 1ª tela +3–6 s; heap 62–93 MB, 20–21 threads
  (javafx 4, hikari 1, scheduling 1), maior atraso da UI 405 ms (1 pico na subida). Tentativas **sem ganho mensurável**
  (não adotadas): `hibernate.boot.allow_jdbc_metadata_access=false` (44,5 s × 43,7 s sem a opção); AppCDS
  (`AutoCreateSharedArchive`) ficou inconclusivo — o arquivo nem foi gerado e a carga da máquina chegou a 150 s.
  Fases da subida: ~12 s varredura de classes/beans, ~10 s Hibernate, ~9 s beans restantes. Repetir em máquina ociosa antes
  de otimizar; sem "antes/depois" de correção porque nenhuma correção se provou.
- **Startup, antes/depois (2026-12-22, e2e, pool 3, máquina com ~14 JVMs de outros serviços)**. Antes: 27–30 s até a tela de
  login (contexto Spring ~23 s + 4 s do FXML de login). Linha do tempo: ~3 s varredura, 2,4 s até o Hikari, ~4 s Hibernate,
  ~7 s beans/validação das 30 queries HQL dos repositórios (ANTLR) e carga de classes do jar aninhado, 4 s tela de login.
  Mudanças adotadas: (1) JVM `-XX:TieredStopAtLevel=1 -XX:+UseSerialGC` (só C1; ~-8 s sozinho) via novo `executar-pdv.cmd`
  (opções extras em `PDV_JAVA_OPTS`); (2) `spring.data.jpa.repositories.bootstrap-mode=deferred` (repositórios em thread de fundo).
  **Depois: 16,4–17,4 s (6 de 6 subidas, ~-40%), meta < 20 s atingida.** Testes: 123 ok, jar reconstruído.
  Descartados: `spring.main.lazy-initialization` (sem ganho, 28,6 s); `bootstrap-mode=lazy` (17,6 s mas **deadlock** em 2 de 5
  subidas: `getBean` na init × inicialização do repositório em outra thread — não usar); jar extraído (sem ganho);
  AppCDS dinâmico (`AutoCreateSharedArchive`) travou/lentidão de 100 s — não usar. Pré-carga de produtos/sync: não há na
  subida (sync desligado por padrão; imagem padrão leva <1 s). Sobra ~4 s de FXML do login e ~3 s de varredura — próximo
  passo seria AOT do Spring (não tentado).
Sincronização ERP→PDV: `SincronizacaoPullCursorIT` (schema `cactus_pdv_e2e`, ERP simulado) prova cursor só avança após a
última página, falha de página/registro mantém o cursor e grava o erro, retentativa converge sem duplicar, `desde` é enviado.

## Verificação em janela real do Windows, 2026-12-20
O usuário não via as mudanças de design. Rodado o PDV de verdade (JavaFX, janela real, schema `cactus_pdv_e2e`) e
capturada a tela (Robot/CopyFromScreen DPI-aware) em cada etapa do fluxo: login, recuperação de cupom, venda, F11,
F5, F6, F8, F9, F1, F7 (pagamento), menu F12, abrir movimento, consulta de cupom/produto, sincronização, periféricos.
- **Achado 1 (causa provável do "não vi nada")**: `target/cactus-pdv-1.0-SNAPSHOT.jar` era de 18/12 (anterior às passadas); e
  `mvnw -o package` **falha no repackage** (plugin Spring Boot fora do cache offline) deixando um jar *fino* de 2,5 MB que
  não executa com `java -jar`. O jar executável (73 MB) só sai com `mvnw package` online. A tela de venda atual JÁ tinha o
  visual novo (cabeçalho azul, grid clara, FINALIZAR verde) quando executada do código atual.
- **Achado 2 (design)**: as demais telas ainda usavam o Modena cinza (tabelas com degradê, botões 3D, combos), cabeçalho de
  tabela branco sobre cinza em "Itens" da consulta de cupom, "TOTAL FINAL" branco sobre branco, mesmo ícone em todas as
  formas de pagamento, alertas cortando o texto ("abert...").
- **Correções**: `pdv-controles.css` (tema base de tabela/botão/combo/campo, aplicado a toda janela por `PopupPadrao`,
  inclusive a principal); ícone padrão por forma de pagamento (PIX/cartão/boleto/vale/dinheiro); `.cc-total-*`, `.cc-btn-buscar`;
  alerta com quebra de linha; botões de pagamento sem moldura 3D.
- **Bug real achado rodando**: `CancelamentoVendaService.motivoBloqueio` lançava LazyInitializationException ao selecionar
  um cupom na Consulta de Cupom (turno lazy fora da sessão) → "Erro inesperado". Corrigido recarregando o cupom na transação.
- **Pendente/não corrigido (lógica, fora do escopo de design)**: após logoff e novo login SEM movimento, a tela de venda
  em cache mostra os itens do cupom do operador anterior (grid com itens, contadores 0). Candidato a limpar `telaPdvCache` no logout.
- **Não validado em janela real**: fechamento de caixa, conferência, sangria/suprimento confirmados, quiosque, salão/mesas,
  TEF, tela de licença bloqueada; telas de gerente só até o menu/sincronização/periféricos (antes do ajuste de CSS).

## Validação em janela real, 2026-12-20 (2ª passada, schema `cactus_pdv_e2e`)
- Vazamento entre operadores corrigido: `Pdv4Controller` é singleton e mantinha `itensVenda`/`clienteAtual` após o logout; `notificarLogout()` agora limpa e `showLoginScene()` sempre descarta o cache. Teste `Pdv4ControllerLogoutTest`. Troca caixa.jonas → gerente.marcos mostrou a tela limpa.
- Validadas em janela real: abrir movimento, sangria, suprimento, conferência cega (esperado oculto até F2; 200−50+30 = 180 confere), alertas, reimprimir, pagamento, sincronização, periféricos.
- Corrigido: alerta cortava a 2ª linha ("... nada foi"/"Será necessária autorização de") — `PopupPadrao.ajustarAlturaDaMensagem`; Conferência com cabeçalho cinza/botões cinza e colunas desalinhadas (agora azul/contorno, colunas alinhadas); botão "VALE ALIMENTAÇÃO" cortado (largura mínima 140, cresce).
- Não validado: fechamento de caixa (F1 do menu), quiosque, salão/mesas, TEF, licença bloqueada. Menor: diálogos de Sangria/Suprimento com espaço vazio abaixo dos botões; ESC não sai da conferência após a contagem travada (usar CANCELAR).

## Validação em janela real, 2026-12-22 (3ª passada, schema `cactus_pdv_e2e`, jar via `java -jar`)
- Corrigido: diálogos de Sangria/Suprimento com espaço vazio (cena agora de altura calculada, `USE_COMPUTED_SIZE`); ESC na Conferência de Caixa
  não saía depois da contagem travada (campo não editável consumia o ESC) — agora filtro no root, sai direto e pede confirmação ("descarta sem gravar")
  se a contagem já estava travada; Salão de Mesas SEM mesas cadastradas não registrava ESC/F5 (retorno antecipado antes de `registrarAtalhosGlobais`) e o F5
  caía no atalho de cliente do PDV por baixo — corrigido; popups altos (Menu 750, Relatório Z 780→740, Periféricos 720, Devolução 620) passam por
  `StageManager.cenaAjustadaAoMonitor` (limita à área útil do monitor com rolagem vertical; antes cortavam em tela 1366×768); quiosque: itens com fonte 22px e
  sem zebra nas linhas vazias.
- Validadas em janela real: fechamento de caixa/Relatório Z (autorização do gerente, "Caixa fechado", bloqueio com cupom aberto), salão/mesas (cards por setor, abrir mesa,
  lançamento; erro "loja sem mesas habilitadas"), quiosque (modo `quiosque.habilitado=true` + TEF simulado), licença bloqueada (cache `B/F` → alerta no abrir movimento), tela sem movimento.
- Não validado: TEF real (só simulado), polimento visual do Salão (tabela/botões cinza-escuro próprios de `salao-mesas.css`, fora do tema azul de `pdv-controles.css`).
- Operacional: no e2e a senha do `gerente.marcos` foi redefinida (descartável); MySQL local estava no limite de conexões (15 JVMs × pool 10) — subir o PDV de teste com
  `-Dspring.datasource.hikari.maximum-pool-size=3`. Dados de teste (mesas 901-904, cache de licença B, PERMITE_MESAS) foram revertidos.
- **Salão/mesas no tema azul (2026-12-22)**: `salao-mesas.css` (compartilhado por Salão, Abertura de Mesa/Comanda, Lançamento de Mesa/Comanda, Comandas abertas, Buscar conta) saiu do cinza-escuro: cabeçalho da tabela de itens `#3F423F` → azul `#1f4f9e`, seleção/zebra azul-claro, botão primário azul `#2969c9`, botão secundário branco com contorno azul (era cinza `#6a6a6a`), rodapé de ação azul-claro. Cards de mesa mantêm cor por situação (verde livre, âmbar ocupada, azul em atendimento). Validado em janela real (jar, schema `cactus_pdv_e2e`, pool 3): salão com 4 mesas (livre/ocupada/atendimento) legível, abrir mesa 902 por busca, lançamento de item (gravou item 2). Dados de teste (mesas 901-904, contas, PERMITE_MESAS/COMANDAS) revertidos; senha do `gerente.marcos` no e2e redefinida (descartável). Limitação da captura: janela maior que a tela, rodapé/botões do lançamento ficaram fora do print (só validados por CSS). Obs.: inserir dados de teste via `docker exec mysql` sem `--default-character-set=utf8mb4` gera acentos quebrados ("SalÃ£o") — artefato do teste, não bug do PDV.

## Salão: fluxo completo de bar/restaurante + divisão de conta (2026-12-23)
Auditoria: já existiam abrir mesa/comanda/delivery, lançar item (com observação/qtd), cancelar item, importar a conta inteira para um cupom (F8) e vincular na finalização. **Faltavam** (e foram feitos): taxa de serviço, pré-conta, transferir itens, juntar contas, autorização no cancelamento de item, e toda a divisão de conta.
- **Taxa de serviço**: `LOJA_CONFIGURACAO.TAXA_SERVICO_PERCENTUAL` (padrão 10) e `TAXA_SERVICO_PADRAO` (S = conta nasce cobrando). Por conta: `CONTA_ABERTA.APLICA_TAXA_SERVICO` (liga/desliga no F2 → "Taxa de serviço", bloqueado depois de dividir), percentual com snapshot na abertura, `VALOR_TAXA_SERVICO` recalculado com os itens ativos e somado ao `VALOR_TOTAL`. No cupom entra como acréscimo rateado nos itens (`DescontoAcrescimoService.aplicarEmVendaTotal`), então total do cupom = total da conta/parte.
- **Tela de Lançamento (Mesa e Comanda)**: botão/atalho **F2 "Conta"** (`ContaSalaoAcoes`): 1 Pré-conta (ESC/POS pela impressora do caixa + prévia em tela, 40 colunas, `PreContaFormatter`, "não é documento fiscal"), 2 Taxa de serviço, 3 Dividir, 4 Transferir itens para outra conta, 5 Juntar com outra conta (origem fica `X`, mesa libera). Cancelar item (F1) agora exige gerente/supervisor (`AutorizacaoGerencialDialog`, API existente) e grava quem autorizou no motivo.
- **Divisão — modelo escolhido (coerente com NFC-e; item nunca duplica)**: migration `V10__salao_taxa_servico_divisao_conta.sql` (`CONTA_ABERTA_PARTE`, `CONTA_ABERTA_ITEM.ID_CONTA_ABERTA_PARTE`).
  - **(a) Por itens**: cada parte reserva itens (um item pertence a no máximo uma parte, FK) e vira **cupom/NFC-e próprio**, pago no caixa com as formas e o troco que o cliente quiser ("Enviar parte ao caixa" → `IntegracaoContaPdvService.importarParteParaCupom`). Taxa rateada pelo valor dos itens; a última parte absorve os centavos (Σ partes = total da conta). Cancelar o cupom devolve a parte a pendente; finalizar fatura a parte; a conta só vira `F` quando não resta item livre nem parte aberta.
  - **(b) Partes iguais** (N pessoas, resto de centavos nas primeiras: 56,27/2 = 28,14 + 28,13) e **(c) valor livre** (≤ saldo): não há como atribuir item a pessoa, então cada parte é **pagamento parcial** (forma + valor recebido; **troco por parte**, só em forma que aceita troco). O restante da conta fecha num **cupom único** (F8 → Encerramento) com uma linha de pagamento por parte (pré-carregadas em `EncerramentoVendaController.preCarregarPagamentosDasPartes`). TEF das partes de cartão ocorre nesse fechamento. `validarFechamento`: todas as partes E/V recebidas e Σ = restante exato, senão recusa.
  - **Estorno de parte**: pendente/recebida → libera itens e devolve o valor ao saldo; parte faturada por itens → cancela o cupom via `CancelamentoVendaService` (gerente + justificativa ≥15) e reabre a conta; parte em atendimento no caixa → cancelar o cupom lá primeiro; parte paga no cupom único → cancelar a venda inteira (Consulta de cupom).
  - **Retomar**: o estado das partes está no banco; reabrir a conta mostra a divisão como ficou (`DivisaoContaService.listarPartes`).
- Correção de latente: `IntegracaoContaPdvService.vincularAposFinalizar/liberarSeImportada` recarrega a conta pelo id (o cupom vem desanexado e a conta é proxy → `LazyInitializationException` que o `catch` do Encerramento só logava, deixando a mesa presa em `E`).
- **Testes**: `DivisaoContaCalculadorTest` (7, unit: taxa, centavos, rateio, troco, pré-conta) e `DivisaoContaServiceIT` (6, schema `cactus_pdv_e2e`: taxa nasce ligada/desliga, divisão por itens com 2 cupons e sem item duplicado, cancelar cupom da parte, partes iguais com troco + cupom único, valor livre/saldo/estorno, transferir e juntar). `mvnw test` verde (138 testes, 4 skipped pré-existentes).
- **Janela real** (jar, `cactus_pdv_e2e`, pool 3, PID próprio): salão com mesa ocupada R$ 56,27, lançamento com tabela/botões no tema azul e botão F2, menu "Ações da conta" (taxa 10% "COBRANDO"), diálogo "Dividir a conta" (saldo, serviço R$ 5,12), partes iguais gerou 28,14 + 28,13 e o aviso "Selecione a parte" nas ações sem seleção. **Não validado em janela**: receber parte/enviar ao caixa/estorno/transferir/juntar (a captura disputou o foco com outras janelas do PDV de outro agente; cobertos pelo IT, não pela UI). Dados de teste (mesas 961/962, conta, movimento 24) revertidos.
- Pendências: impressão da pré-conta não testada contra impressora física; taxa de serviço não discrimina na NFC-e (vai como acréscimo rateado nos itens, não como linha própria); `gerente.marcos` do e2e ficou com a senha de teste `Teste@123`; `max_connections` do MySQL local foi elevado para 250 em runtime (os serviços do ERP estavam saturando as 151, não persiste após reiniciar o container).

## Autorização gerencial por cartão de identificação + senha (2026-12-23)
Antes: toda ação com alçada (cancelar cupom/item, desconto/acréscimo acima do limite, sangria/suprimento, fechamento, devolução, reimpressão, Relatório Z, troca de operador, desbloqueio gerencial, quiosque) pedia login+senha do gerente/supervisor num popup. Agora o gerente/supervisor também autoriza **passando o cartão de identificação (leitor que digita o código) + digitando a senha**.
- **Componente único**: `AutorizacaoGerencialDialog` (modos "Usuário + senha (F2)" e "Cartão + senha (F3)"; lembra o último modo; campo do cartão e a senha são mascarados; ENTER do leitor vai para a senha; erro inline sem fechar; ESC cancela). Auditados os 13 pontos de chamada: os 10 controllers que já usavam o diálogo (`Pdv4`, `Desconto`, `OperacaoCaixa`, `Devolucao`, `ConsultaCupom`, `RecuperarCupom`, `RelatorioZ`, `MenuPrincipal`, `TelaBloqueio`, `Quiosque`) + os 3 que tinham popup/campos próprios e **migraram** (`LoginController` — trocar operador/retomar caixa —, `IniciarMovimentoController` — abertura de movimento; a seção "Autorização" da tela virou um botão "Autorizar (F2)" que abre o mesmo diálogo). Não sobrou tela pedindo gerente fora dele (exceto a confirmação de senha do PRÓPRIO operador, que não é alçada).
- **Regra** em `AutorizacaoGerencialService` (`service/autorizacao/`): só G/S autoriza (operador comum com cartão + senha certa é recusado e auditado); mensagem de credencial inválida genérica (não revela se o cartão/login existe); **limite de tentativas** (`cactus.pdv.autorizacao.max-tentativas`=5, `bloqueio-segundos`=300) por login/cartão e, com folga ×3, pelo terminal inteiro; bloqueio mostra "Aguarde N min". Regra de "mesma pessoa" mantida como estava (o gerente logado pode autorizar a si mesmo; não havia regra de segundo usuário — o rastro grava solicitante e autorizador). Senha validada local (BCrypt), então **funciona offline** como o login.
- **Cartão**: `PDV_OPERADOR.CRACHA_HASH` (migration **V11**, `CHAR(64)`, UNIQUE) guarda só o **HMAC-SHA256** do código (segredo `cactus.pdv.autorizacao.cracha-segredo`, trocar em produção); o código em claro nunca é gravado nem logado nem vai para a auditoria. Cadastro: menu F12 → **"Cartão Autoriz." (K)**, só G/S (`CrachaGerencialDialog`): escolhe o usuário (supervisor só enxerga o próprio), passa o cartão e confirma com a **senha do titular**; cartão único por pessoa; "Remover cartão".
- **Auditoria**: `PDV_AUTORIZACAO_GERENCIAL` (migration V11): data, ação, método (`LOGIN_SENHA`/`CRACHA_SENHA`), resultado (A/N/B-bloqueada), motivo, autorizador, operador solicitante, caixa, cupom. Gravada em transação própria (`REQUIRES_NEW`) — bug real pego na janela: `LoginService` é `readOnly` e o INSERT falhava com "Connection is read-only" em silêncio.
- **ERP**: **nenhuma mudança**. O cartão é local do PDV; a sincronização de operadores (`ImportadorCadastroErp.importarOperador`) não toca em `CRACHA_HASH` (sobrevive ao pull) e operador bloqueado/inativo no ERP continua com senha invalidada → cartão+senha também falha. Futuro (se quiser cadastrar o cartão no ERP): `Usuario.crachaHash` no `seguranca-service` + campo em `OperadorSincronizacaoResponse` + `importarOperador` (o ERP precisaria do mesmo segredo/algoritmo de hash).
- **Testes**: `AutorizacaoGerencialServiceTest` (8 unit: cartão ok/nível/erro genérico/bloqueio e liberação/vínculo/hash), `AutorizacaoGerencialIT` (2) e `AutorizacaoAuditoriaSomenteLeituraIT` (regressão do bug acima) no `cactus_pdv_e2e`.
- **Janela real** (jar, `cactus_pdv_e2e`, pool 3): cadastro do cartão pelo menu; desbloqueio gerencial com Usuário+senha (erro inline, 3 erros → "Muitas tentativas… Aguarde 5 min") e Cartão+senha (erra a senha → "Cartão ou senha inválidos."; acerta → desbloqueia; linhas N e A na auditoria). Achados e corrigidos na janela: (1) o `PopupPadrao` só liga/desliga as letras-atalho olhando se há campo na cena — num `TabPane` o modo inativo não existe e digitar "CARD…" acionava **Cancelar (C)**; trocado por seletor + `StackPane` com os dois modos sempre na cena; (2) foco inicial caía no botão; (3) diálogo cortado com cabeçalho de 2 linhas. Dados de teste (operadores/colaboradores/auditoria) removidos do e2e.
- Pendências: leitor de cartão real não testado (simulado por teclado — o leitor "teclado/wedge" é o contrato); cartão magnético com tarja pode enviar prefixos/sufixos (ex.: `;...?`) — hoje só `strip()`; se necessário, normalizar por regex configurável.

## Trava de schema nos testes + validação ponta a ponta em janela (2026-12-23)

### Incidente: migrations V9–V11 no schema real `cactus_pdv`
- Estado (SELECT somente leitura em `flyway_schema_history`): V9 `pdv reimpressao` (03:28:00 UTC), V10 `salao taxa servico divisao conta` (03:28:01), V11 `cracha autorizacao gerencial` (03:28:02), todas `success=1`, em 2026-12-23. O schema real está na V11. As migrations são aditivas e **não foram revertidas**.
- Causa: ITs `@SpringBootTest` sem URL própria (`CancelamentoVendaServiceIT`, `SincronizacaoEnvioServiceIT`, `SincronizacaoPainelServiceIT`, `SincronizacaoPullServiceIT`) caíam no `application.properties` (`cactus_pdv`). Ficam fora do padrão do Surefire, mas rodam com `-Dtest=...`/padrão amplo; o `pdv.log` mostra a thread `[main]` (contexto de teste) com a URL `.../cactus_pdv`.
- Correção (trava): `src/test/java/.../config/GuardaSchemaTeste` (`ApplicationContextInitializer` registrado em `src/test/resources/META-INF/spring.factories`) roda antes do contexto/Flyway e lança `TRAVA DE TESTE` se a URL não for H2, Testcontainers ou MySQL no schema `cactus_pdv_e2e`. `src/test/resources/config/application.properties` aponta para o e2e por padrão (`SPRING_DATASOURCE_URL` e `@SpringBootTest(properties=)` ainda sobrescrevem, e a trava continua valendo). `MontadorPayloadErpBancoRealTest` chama a mesma validação. Teste da trava: `GuardaSchemaTesteTest`; também validado rodando um IT com `SPRING_DATASOURCE_URL=.../cactus_pdv_inexistente` (4 erros `TRAVA DE TESTE`) e sem variável (conecta no e2e, 4 testes verdes).

### Validação em janela real (`java -jar`, schema `cactus_pdv_e2e`, pool 3)
Log conferido antes de qualquer ação: `Database JDBC URL [jdbc:mysql://localhost:3306/cactus_pdv_e2e]`, Flyway V11 em dia. Capturas em scratchpad da sessão.

| Fluxo | Resultado |
|---|---|
| Login operador | passou |
| Abrir movimento com fundo + autorização por usuário | passou (aviso "já possui movimento aberto" uma vez, não reproduzido: a investigar) |
| Venda por GTIN / quantidade (F3) / pesquisa F11 | passou |
| Desconto de item dentro do limite | passou |
| Desconto acima do limite com gerente | **não validado** (`PERMITE_DESCONTO_ACIMA_LIMITE` é lido uma vez por sessão) |
| Cancelar item com gerente (usuário) | passou, mas expôs bug do total (corrigido, abaixo) |
| Cliente por CPF (F5) | passou |
| Pagamento misto dinheiro+PIX, finalização | passou; total do cupom estava errado (corrigido) |
| Reimpressão / consulta de cupom | passou (aviso de impressora não configurada, esperado) |
| Devolução com autorização por cartão+senha | passou (auditoria `CRACHA_SENHA`) |
| Sangria / suprimento | passou |
| Bloqueio de tela + desbloqueio | passou |
| Cancelar venda inteira (cartão+senha) | passou |
| Retomada de cupom em aberto após reiniciar o PDV | passou (diálogo "Cupom em aberto encontrado") |
| Salão: abrir mesa, lançar itens, pré-conta (serviço 10%) | passou |
| Transferir item / juntar mesas | passou |
| Dividir por itens (parte enviada ao caixa e paga) | passou, após correção (abaixo) |
| Dividir em partes iguais, receber cada parte (dinheiro com troco 4,26, crédito) | passou |
| Fechar a conta (Ctrl+F12): cupom só com itens livres, pagamentos das partes pré-carregados | passou (31,47) |
| Troca de operador (autorização gerente) e retomada pelo novo operador (cartão+senha) | passou |
| Fechamento de movimento + Relatório Z (cartão+senha), divergência 0,00 | passou |
| Estornar parte, valor livre, formas TEF/cartão real | não exercitados |

### Bugs corrigidos
1. `VendaService`: `VALOR_TOTAL_DOCUMENTO` ignorava desconto/acréscimo do cabeçalho ao cancelar item (cliente cobrado a mais, ex.: 21,59 em vez de 21,09). Agora `documentoLiquido` = produtos − desconto + acréscimo, e o cancelamento subtrai o bruto do item e o desconto/acréscimo próprios dele.
2. Parte por itens enviada ao caixa herdava os pagamentos das partes iguais/valor (troco de 13,74 indevido): `preCarregarPagamentosDasPartes` só vale para o cupom de fechamento (`DivisaoContaService.cupomEhDeParteEmAtendimento`).
3. Valor sugerido ao receber parte vinha como `15,740000`: agora 2 casas.
4. Linha de pagamento adicionado mostrava ícone "▯" para forma sem ícone cadastrado (usa o ícone padrão por forma, cor via API do FontIcon). Verificar na próxima passada em janela se o glifo aparece.

### Pendências observadas (não corrigidas)
- Pré-visualização "Importar mesa" lista todos os itens e o total cheio (49,20) mesmo com partes já pagas; o cupom importado está correto (só itens livres).
- Fechamento mostra "Saldo esperado" antes da contagem (não é cego); ver política da loja.
- Barras de rolagem horizontais em Cancelar Item e Pesquisar Clientes; cabeçalho desalinhado em Consulta de Cupom; Menu Principal corta a seção "Sistema" (rola); formas PIX/CRÉDITO/DÉBITO duplicadas nos dados legados do e2e.

### Correção das pendências da validação ponta a ponta (2026-12-23)
- **Importar mesa/comanda (pré-visualização)**: `BuscarContaController` lista só itens `estaAtivoELivre()` e o total é o **restante a cobrar** (`DivisaoContaService.saldoADividir`), igual ao cupom que será importado (partes já pagas/reservadas ficam de fora).
- **Fechamento cego**: `cactus.pdv.conferencia.cega` já existia (padrão `true`, agora explícito em `application.properties` e desligável por `CACTUS_PDV_CONFERENCIA_CEGA=false`), mas só valia para a **Conferência de caixa**. A tela do fechamento (**Relatório Z**, `RelatorioZController`) mostrava "Saldo esperado" e a divergência ao vivo; agora, no modo cego, o saldo vem mascarado (`•••••`), a divergência não é calculada na tela, e o esperado/divergência só aparecem no aviso "Caixa fechado" depois de gravar. O fechamento continua gravando a divergência. Testes seguem verdes (141, 4 skipped).
- **Rolagem horizontal** (Cancelar Item, Pesquisar Clientes) e **cabeçalho da Consulta de Cupom**: as tabelas somavam larguras maiores que o card; passam a usar `CONSTRAINED_RESIZE_POLICY` (colunas se ajustam, sem barra horizontal; também nas duas tabelas da Consulta de Cupom, causa provável do cabeçalho deslocado). **Não validado visualmente** (ver abaixo).
- **Menu Principal**: botões 110 → 72 px, ícone 24, espaçamentos menores (5 linhas de botões + cabeçalho ≈ 660 px, cabe em 1366×768 sem rolagem). Só por cálculo, não visto em janela.
- **Ícone "▯" da forma de pagamento**: os literais padrão (`mdi2q-qrcode`, `mdi2b-barcode`, `mdi2t-ticket-percent`, `mdi2c-credit-card`, `mdi2c-cash`) existem no pacote Ikonli 12.4.0. O "▯" vem de um **literal cadastrado inexistente** na forma; `EncerramentoVendaController.iconeDaForma` agora valida o literal nos handlers do Ikonli e cai no ícone padrão (com aviso no log) nos botões e nas linhas de pagamento.
- **Janela real (refeita, 2026-12-23)**: o "login em branco" **não era regressão do startup** (login em ~26 s com 16 JVMs do ERP rodando): é o pipeline D3D do JavaFX nesta sessão, que não pinta nada; com `-Dprism.order=sw` (via `PDV_JAVA_OPTS`) a tela aparece. Em sw, janelas modais novas só pintam depois de um evento de teclado (ex.: Shift) — artefato de captura, não bug do PDV. Jar copiado para o temp, schema `cactus_pdv_e2e` conferido no log, pool 3, snapshot `mysqldump` antes e restauração depois (movimento, mesas 971/972, contas, `PERMITE_DESCONTO_ACIMA_LIMITE` e `PERMITE_MESAS` voltaram ao estado original).
  - **Validado**: desconto acima do limite com `PERMITE_DESCONTO_ACIMA_LIMITE=S` (R$ 10,00 em 50,40 = 19,84% → "exige autorização gerencial" → gerente → total 40,40); valor livre (parte "Ana" R$ 30,00: saldo 106,92 → 76,92, receber com forma e valor entregue); estorno de parte (volta ao saldo 106,92); fechamento cego no Relatório Z (saldo esperado `•••••`, divergência "revelada após fechar"); Cancelar Item e Pesquisar Clientes sem barra horizontal; cabeçalho da Consulta de Cupom alinhado à esquerda; Menu Principal compacto (5 linhas de botões, ~560 px lógicos de altura, sem rolagem).
  - **Bug real achado e corrigido na janela**: minha 1ª tentativa de `columnResizePolicy="$TableView.CONSTRAINED_RESIZE_POLICY"` não resolve no FXML e derrubava Cancelar Item/Pesquisar Clientes/Consulta de Cupom com "Erro inesperado" (jar de `-DskipTests` não pega isso). Trocado por `<columnResizePolicy><TableView fx:constant="CONSTRAINED_RESIZE_POLICY"/></columnResizePolicy>`. O Menu Principal, ainda alto demais (botões em coluna), passou a botões horizontais (ícone ao lado do texto, 56 px) e cena de 620 px.
  - **Cabeçalho da Consulta de Cupom**: título centralizado sobre células à esquerda; `.cp-tabela`/`.cc-tabela-itens` agora alinham o cabeçalho à esquerda.
  - **Não visto**: total do preview "Importar mesa" (a janela é maior que a tela 1536x960 e o rodapé ficou fora da captura; a lista mostrou os 2 itens livres, correto); o aviso de revelação após gravar o fechamento (Enter não confirmou o fechamento em janela); ícone "▯" (nenhuma forma sem ícone nos dados do e2e).
  - Observação: "Qtd" no Cancelar Item aparece como `1.000000` (formatação com 6 casas), a polir.

## Sincronização ligável sem adivinhação (2026-12-23)
Causa recorrente de "produtos do ERP não aparecem no PDV": sync desligada por padrão e sem variáveis `CACTUS_SYNC_*`. Entregue: `executar-pdv-sync.cmd` + `sync.env.exemplo` (sync.env no .gitignore), indicador de estado (`EstadoSincronizacao` + `IndicadorSincronizacao`, cabeçalho da venda e login, classes `sync-*` em `pdv-controles.css`) e "Testar conexão" (F9, `DiagnosticoConexaoSincronizacaoService`). Testes unitários com HTTP mockado. Pendente do usuário: gerar/guardar o secret do client da loja no `sync.env`.
