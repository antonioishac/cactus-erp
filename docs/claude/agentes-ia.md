# AGENTES DE IA (`agentes-service`, Spring AI) — análise e roadmap (2026-12-19, só análise)

Pedido: um serviço com Spring AI e conceito de agentes, diferencial do ERP + PDV + e-commerce. Primeiro caso: produtos sem imagem (agente acha, trata e publica, e o PDV recebe via sincronização). Depois: agentes financeiros que ajudam o administrador.

## 1. Princípio de desenho (o que separa diferencial de brinquedo)
1. **Agente propõe, regra de negócio dispõe.** O agente nunca grava direto em tabela de negócio: ele gera uma **proposta** (`AGENTE_PROPOSTA`) com evidência (fonte, confiança, justificativa). Cada tipo de ação tem política: `AUTO` (aplica sozinho, só se confiança alta e risco baixo), `REVISAO` (fila de aprovação humana), `SOMENTE_SUGERIR`. Padrão do cliente = `REVISAO`.
2. **Tudo passa pelas APIs existentes** (token de serviço, mesmos RBAC e auditoria). Assim o que o agente altera entra na outbox e **sincroniza com o PDV pelo mesmo caminho de qualquer edição manual** (nada de caminho paralelo de sync).
3. **Auditável e reversível**: toda execução grava prompt resumido, ferramentas chamadas, custo em tokens, decisão e quem aprovou. Imagem trocada pelo agente guarda a anterior.
4. **Dado do cliente é privado**: o que sai para o modelo é o mínimo (nome/GTIN do produto; agregados financeiros, nunca CPF/CNPJ de clientes). Provedor de LLM configurável por tenant (Anthropic, OpenAI, local via Ollama) e **desligável**; limite de gasto mensal por empresa.
5. **Determinístico onde dá**: cálculo (previsão, régua de cobrança, conciliação) é código/SQL; o LLM entra para interpretar, explicar, priorizar e redigir. Número que o administrador vê não vem de "achismo" do modelo.

## 2. Arquitetura
- Novo módulo `agentes-service` (porta livre seguinte, padrão de pacotes por camada). Spring AI: `ChatClient` + **tool calling** (ferramentas = clientes HTTP finos para cadastro-base, estoque, financeiro, vendas...), `Advisors` para memória/log, saída estruturada (records) para forçar o formato da proposta, `VectorStore` (pgvector não existe aqui; usar MySQL 9 `VECTOR` ou Qdrant opcional) só se algum agente precisar de busca semântica (ex.: casar produto ↔ catálogo).
- **Orquestração por agente especializado + um "despachante"**: cada agente é uma classe com objetivo, ferramentas permitidas e orçamento; execução agendada (Quartz/`@Scheduled` + virtual threads) ou por evento (RabbitMQ: `produto.criado`, `titulo.vencido`).
- Tabelas: `AGENTE_CONFIG` (empresa, agente, política, limite, ativo), `AGENTE_EXECUCAO`, `AGENTE_PROPOSTA` (estado PENDENTE/APROVADA/REJEITADA/APLICADA/REVERTIDA, evidência JSON, confiança), `AGENTE_CUSTO`.
- Tela no ERP: **"Central de Agentes"** (fila de propostas com antes/depois, aprovar em lote, ligar/desligar, custo do mês) + alertas no sino do mobile-bff já existente (Cactus Insights vira a "voz" dos agentes).

## 3. Agente de Imagens de Produto (primeiro entregável)
Fluxo: detectar → identificar → buscar → avaliar → tratar → propor → publicar → sincronizar.
1. **Detectar**: produtos ativos sem `ProdutoImagem` (consulta indexada), priorizando os mais vendidos/mais ativos no PDV.
2. **Identificar** (o "entender qual é o produto"): GTIN/EAN quando existe (identificação certa, barata); senão nome + marca + unidade, com o LLM normalizando ("REFRIG COLA 2L" → "Refrigerante Cola 2 litros"). Também grava descrição curta/descrição PDV melhorada como proposta separada.
3. **Buscar** — ordem de fontes, da mais segura à mais arriscada:
   - bases abertas/licenciadas por GTIN: **Open Food Facts** (alimentos, licença aberta), **Cosmos/Bluesoft** (API paga, catálogo BR com GTIN e foto), catálogo do fabricante/distribuidor quando o cliente tiver;
   - busca de imagens na web (Brave/Bing Image Search API, licença filtrável) só como último recurso e **sempre em REVISAO**;
   - **geração por IA** (modelo de imagem) apenas para itens sem foto achável, marcada como "ilustrativa".
4. **Avaliar com visão**: o modelo multimodal confere se a imagem é *mesmo* o produto (marca, sabor, gramatura legível), descarta foto de outro item, com marca d'água, logo de loja, baixa resolução, pessoa/mão segurando, múltiplos produtos. Gera `confiança` + motivo.
5. **Tratar** (pipeline determinístico, sem LLM): remover fundo (rembg/U²-Net local ou API), centralizar com margem, fundo branco/transparente, redimensionar em **variantes** (PDV 256×256 PNG leve, e-commerce 1200×1200 WebP + miniatura), compressão, corrigir orientação. PDV tem tela pequena/hardware modesto: a variante PDV é o que importa.
6. **Propor/publicar**: grava no GED (arquivo) e cria `ProdutoImagem` com `origem=AGENTE`, `fonte`, `licenca`, `confianca`. Confiança ≥ limiar e fonte licenciada + política AUTO → aplica; senão cai na fila.
7. **Sincronizar**: a criação passa pela API de produto → outbox → PDV. **Lacuna a verificar no PDV**: hoje `ProdutoImagem` sincroniza como URL? O PDV precisa de imagem **local/cacheada** (offline). Plano: sync envia URL + hash da variante PDV; PDV baixa em background para cache, com `HASH_REGISTRO` já existente para detectar troca. Confirmar no `BANCO_PDV.md`/mapa de sync antes de codar.
- **Riscos e decisões**: (a) **direitos autorais** — imagem de terceiro baixada da web pode violar copyright; por isso licenciada/aberta primeiro, web só com revisão e registro da fonte, e o contrato do cliente precisa de cláusula de responsabilidade; (b) erro de identificação (sabor/tamanho errado) — a visão + revisão mitigam, e lote grande vira amostragem; (c) custo — GTIN-primeiro evita 90% das chamadas caras; (d) scraping de site de terceiros é frágil e pode violar termos: **evitar**, usar APIs.

## 4. Agentes financeiros (para o administrador)
Todos leem `financeiro-service`, `vendas`, `contabilidade`, `estoque`; escrevem só propostas/alertas.
1. **Agente de Cobrança**: prioriza inadimplentes por valor × probabilidade de pagar (histórico), sugere régua (WhatsApp/e-mail/SMS), **redige a mensagem** no tom certo, propõe renegociação dentro de limites configurados. Ação AUTO opcional: enviar lembrete antes do vencimento.
2. **Agente de Fluxo de Caixa**: projeta 30/60/90 dias (títulos a receber/pagar + sazonalidade das vendas + folha), **avisa "vai faltar caixa dia X"** com causa e opções (antecipar recebível, adiar pagamento, renegociar), explicando em linguagem simples.
3. **Agente de Conciliação**: sugere casar extrato OFX com títulos/movimentos (hoje a conciliação automática é regra; o agente resolve os que a regra não casa — valores agrupados, descrição truncada) e classifica lançamento novo na natureza financeira certa aprendendo com o histórico.
4. **Agente de Anomalias**: pagamento duplicado, fornecedor com preço fora do padrão, despesa atípica, desconto/sangria/cancelamento fora do normal por operador/caixa (usa as intervenções do PDV já sincronizadas), margem negativa.
5. **Agente de Compras/Reposição**: já temos a sugestão de compra do Cactus Insights; o agente fecha o ciclo: monta o pedido sugerido, compara cotações, justifica a escolha.
6. **Agente de Preço e Margem**: sugere reajuste quando custo sobe (entrada de NF-e), simula impacto em margem, propõe promoção para giro lento/vencimento próximo (lote) — publica via tabela de preço → PDV.
7. **Agente Contábil/Fiscal (assistente do contador)**: aponta NCM/CST/CFOP suspeito no cadastro, divergência de impostos e pendência de obrigação; **só sugere**, decisão fiscal é do contador (ver decisões pendentes do módulo fiscal).
8. **"Pergunte ao ERP"** (copiloto conversacional): o administrador pergunta "quanto vendi de bebida mês passado vs. anterior?" e o agente executa consultas por ferramentas (somente leitura, escopo da empresa/permissão do usuário) e responde com tabela/gráfico. Alto valor percebido, baixo risco por ser leitura.

Outros candidatos fora do financeiro: cadastro (deduplicar clientes/fornecedores, corrigir endereço por CEP, completar NCM/CEST do produto), e-commerce (descrição SEO, título, categorias), atendimento (responder dúvida de cliente da loja), PDV (sugerir venda casada).

## 5. Roadmap sugerido (cada passo entrega valor sozinho)
- **AG0 — fundação**: módulo `agentes-service`, tabelas de config/execução/proposta, integração Spring AI com provedor configurável, controle de custo, Central de Agentes (fila + aprovar/rejeitar), RBAC (`AGENTES_*`).
- **AG1 — Agente de Imagens** (Open Food Facts + tratamento de imagem + visão + sync PDV) — caso de prova.
- **AG2 — "Pergunte ao ERP"** (somente leitura) e **Agente de Anomalias** (usa dados que já temos).
- **AG3 — Agentes financeiros**: fluxo de caixa, cobrança, conciliação assistida.
- **AG4 — Reposição/Preço/Cadastro**, depois e-commerce/atendimento.
- Medir: propostas aceitas ÷ geradas por agente, tempo economizado, custo de token por empresa — é o que vira argumento de venda e plano comercial (add-on "Cactus IA").

## 6. Decisões adotadas por padrão (reverter se o usuário discordar)
- Política padrão `REVISAO` para tudo; `AUTO` só liberado por agente/empresa e com confiança mínima configurável.
- Imagens: GTIN-primeiro, fontes licenciadas/abertas; web só com revisão; geração por IA marcada como ilustrativa.
- **Modelo comercial (decidido pelo usuário em 2026-12-19): o plano pode ser vendido COM ou SEM IA.** Implementado como chave por empresa (`agente_empresa.ia_habilitada`, desligada por padrão): sem ela nenhum agente roda, nada é gasto e o ERP funciona igual. Limite mensal de tokens por empresa e consumo medido por execução servem para precificar o add-on.
- Provedor de LLM: **estratégia híbrida por camada de tarefa** (ver seção 8), não um provedor único. Tudo abstraído pelo Spring AI (`ChatModel` por perfil: `local`, `nuvem`), configurável por empresa; chave nunca no repo.
- Remoção de fundo local (sem enviar foto de terceiros a mais um serviço).

## 7. Perguntas que só o negócio responde (não bloqueiam AG0)
- Modelo comercial: IA incluída no plano ou add-on cobrado por uso? (define como medir custo por empresa)
- Aceitamos assinar API paga de catálogo (Cosmos) para cobertura de GTIN no Brasil?
- O cliente final aceita dados agregados saindo para um provedor externo de LLM (LGPD)? Se não, precisamos do modo local/Ollama como opção.

## 8. LLM local (Ollama/vLLM: Qwen, DeepSeek...) × nuvem — decisão (2026-12-19)
Não é um ou outro: o custo de token some no local, mas aparece como hardware, operação e perda de qualidade nas tarefas difíceis.
- **Local ganha em**: custo marginal zero por chamada (agentes que rodam em lote, como o de imagens, ficam previsíveis), privacidade total (dado não sai do cliente, resolve LGPD), funciona sem internet, sem dependência de preço/política de terceiro. Pesos com licença permissiva (Qwen na maioria dos tamanhos, DeepSeek) permitem uso comercial; conferir a licença de cada modelo antes de embarcar (Llama tem restrições).
- **Local perde em**: precisa de GPU (ou CPU lenta) — pequeno comércio não tem servidor assim; qualidade e **tool calling confiável** caem nos modelos pequenos (7-14B); raciocínio longo, português fiscal/jurídico e visão fina são mais fracos; alguém precisa atualizar modelo, monitorar, dimensionar fila. Custo de GPU é fixo e só compensa com volume.
- **DeepSeek/Qwen via API hospedada na China NÃO resolve privacidade** (dado sai do país); só os **pesos rodando em infraestrutura nossa/do cliente** contam como "local".
- **Camadas (padrão adotado)**:
  1. *Tarefas simples e volumosas* → modelo local pequeno: normalizar nome de produto, classificar lançamento em natureza, extrair campo, redigir lembrete de cobrança. Qwen3/Qwen2.5 7-14B resolve.
  2. *Visão* (conferir se a foto é o produto) → **Qwen2.5-VL** local; fotos de produto não são sensíveis, então nuvem também é aceitável se faltar GPU.
  3. *Raciocínio e tool calling com várias etapas* ("Pergunte ao ERP", fluxo de caixa explicado, anomalias com causa) → modelo grande: Qwen 32B/72B ou DeepSeek local se houver GPU, **senão nuvem** com dado agregado/anonimizado.
  4. *Fiscal/contábil* → sempre só sugestão, modelo forte.
- **Onde roda**: (a) **servidor de inferência Cactus (multi-tenant, GPU compartilhada)** — melhor custo por cliente e nós controlamos versão; cobra-se como add-on; (b) **no cliente** (on-prem) só para quem exige e tem máquina; (c) nuvem por chave própria do cliente (BYOK) para quem prefere. O cliente escolhe por empresa; padrão = (a).
- **Como não se enganar**: antes de decidir o modelo de cada agente, montar um **conjunto de avaliação** (100-200 casos reais: produtos, lançamentos, perguntas) e medir acerto de Qwen/DeepSeek local × nuvem. Se o local atingir o nível exigido, fica local; o roteador (`ModeloRouter`) permite trocar por agente sem mexer no código. Custo por empresa continua medido em `AGENTE_CUSTO` (tokens na nuvem, GPU-segundos no local) para fixar preço do add-on.
- **Efeito no roadmap**: AG0 já nasce com dois perfis de `ChatModel` e o roteador; AG1 (imagens) roda 100% local (Qwen-VL + remoção de fundo), sendo o melhor caso de prova de "custo zero de token".

## 9. Entregue — AG0 (fundação) + AG1 (agente de imagens), 2026-12-19
- **`agentes-service`** (porta 8096, schema `cactus_agentes`, Spring AI 2.0.1): tabelas `agente_empresa`/`agente_config`/`agente_execucao`/`agente_proposta`/`agente_proposta_anexo`; `ModeloRouter` (LOCAL = Ollama autoconfigurado; NUVEM = Anthropic montado por código só com chave `CACTUS_AGENTES_ANTHROPIC_API_KEY`); `ModeloMedido` conta tokens por execução; `ExecucaoService` (IA ligada? agente ativo? limite mensal? já em execução?) e `PropostaService` (aprovar/rejeitar/reverter/lote; falha vira `FALHOU` e pode repetir); agendamento diário (`CACTUS_AGENTES_CRON`, `@TarefaUnica`); API `/api/v1/agentes`, `/agentes/propostas`, `/agentes/execucoes`. Permissões novas `AGENTES_CONSULTAR/DECIDIR/GERENCIAR` (seguranca V20; client de serviço `agentes-service` com `CADASTRO_PRODUTO_CONSULTAR/EDITAR`, etc.).
- **Agente de imagens (`IMAGENS_PRODUTO`)**: fonte Open Food Facts (GTIN, depois nome) e Cosmos (só com token); download com defesa de SSRF (só https, nunca IP interno, 5 MB, 3 redirecionamentos validados); `TratadorImagem` (achata alfa, limpa fundo liso por flood-fill só se a borda é uniforme e clara, recorta, centraliza em 600×600 branco, JPEG q0.88); `AvaliadorImagem` (visão: resposta fora de JSON válido = confiança zero; qualquer problema limita a 0.6; "não corresponde" limita a 0.3; achado por nome ×0.85). Sem visão disponível **não propõe nada**. Rejeitada não é reproposta.
- **cadastro-base**: `GET /produtos/sem-imagem`, `POST /produtos/{id}/imagens`, `DELETE /produtos/{id}/imagens?url=` (carimbam `dataAtualizacao`, então o pull do PDV pega a mudança como qualquer edição).
- Testes: 14 unitários (GTIN, tratamento, avaliação, SSRF, JSON) + 14 integrados contra MySQL (IA desligada por padrão, política REVISAO/AUTO, aprovar/desfazer, falha e nova tentativa, rejeitada não volta, limite de tokens, isolamento por empresa, permissões) + 4 no cadastro.
- **Central de Agentes (web) entregue 2026-12-19**: `cactus-erp-web/src/features/agentes` (agentes liga/desliga/política/confiança, IA da empresa e consumo de tokens, fila de propostas com foto proposta, aprovar/rejeitar/reverter/lote, execuções com refresh automático). Rota `/agentes/central`, authorities `AGENTES_*`.
- **Achado ao vivo**: Ollama em CPU com modelo de visão 9B leva minutos por produto; o modo "thinking" foi desligado no perfil LOCAL (`SpringAiModelo`). Open Food Facts devolve 503 em busca por nome com frequência; GTIN válido é o caminho confiável. Execução marcada EXECUTANDO fica presa se o serviço reiniciar no meio (expira por ABANDONO).
- **AG2a "Pergunte ao ERP" entregue 2026-12-19** (`agentes-service/copiloto`): `POST /api/v1/agentes/perguntar`; ferramentas só de leitura (`FerramentasErp`: faturamento comparativo, ranking por produto/vendedor/forma de pagamento, valor de estoque, compras por fornecedor) chamando o BI **com o token do próprio usuário** (permissão e empresa dele valem; o modelo escolhe ferramenta e parâmetros, nunca URL/SQL). Respeita a chave de IA e o limite de tokens; cada pergunta vira execução `PERGUNTE_ERP`. Validado ao vivo com qwen3.5:4b em CPU (40-100 s por resposta; 1º uso carrega o modelo). Próximas ferramentas: contas a receber/pagar, saldo de caixa, produtos sem giro.
- **AG2b Agente de Anomalias de faturamento entregue 2026-12-19** (`agentes-service/anomalia`, código `ANOMALIAS_FATURAMENTO`): lê o faturamento diário do BI (Client Credentials, `BI_CONSULTAR` no client `agentes-service`), detecção **estatística** (z ≥ 2,5 e desvio ≥ 30% da média dos 30 dias anteriores, mínimo 14 dias de base; dia sem registro = zero) e o modelo só redige a causa provável (se falhar, texto padrão). Proposta **informativa** (`SOMENTE_SUGERIR`, não altera nada; na tela o botão vira "Dispensar"); não repete aviso do mesmo dia. Próximas anomalias: despesa atípica, pagamento duplicado, cancelamento/desconto por operador.
- **AG3a Agente de Risco de Caixa entregue 2026-12-19** (`agentes-service/caixa`, código `RISCO_CAIXA`): saldo consolidado (`/tesouraria/posicao-caixa`) + fluxo projetado diário de 45 dias (`/relatorios/fluxo-caixa`), conta feita por `ProjetorCaixa` (determinística); avisa o 1º dia de saldo negativo e o pior ponto, o modelo sugere as opções (texto padrão se falhar). Informativo, 1 aviso por semana, confiança fixa 0,75 (só enxerga títulos já lançados). Client `agentes-service` ganhou `BI_CONSULTAR` e `CAIXA_CONSULTAR`. **Faltam no AG3**: cobrança (régua + mensagem) e conciliação assistida.
- **Pendências desta frente**: PDV baixa a foto por URL **sem cache em disco** (offline mostra imagem padrão) — cache local no PDV; BYOK da chave de nuvem por empresa (hoje a chave é do ambiente); AG2 em diante (Pergunte ao ERP, anomalias, financeiros).
