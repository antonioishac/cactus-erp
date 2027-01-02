package br.com.cactusdigital.erp.fiscal.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.common.jpa.PaginatedFetchSupport;
import br.com.cactusdigital.erp.common.saga.SagaOrchestrator;
import br.com.cactusdigital.erp.common.saga.SagaStep;
import br.com.cactusdigital.erp.fiscal.client.CadastroClient;
import br.com.cactusdigital.erp.fiscal.client.VendaClient;
import br.com.cactusdigital.erp.fiscal.client.dto.AliquotaIbsCbsDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.ClassificacaoIbsCbsDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.ClienteFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaConfiguracaoFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.ProdutoFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.TributacaoResolvidaDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.VendaClienteDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.VendaItemClienteDTO;
import br.com.cactusdigital.erp.fiscal.dto.CancelarNotaFiscalRequest;
import br.com.cactusdigital.erp.fiscal.dto.NotaFiscalEletronicaResponse;
import br.com.cactusdigital.erp.fiscal.entity.AmbienteFiscal;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalEletronica;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalEletronicaItem;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalEletronicaXml;
import br.com.cactusdigital.erp.fiscal.entity.SituacaoNotaFiscal;
import br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode;
import br.com.cactusdigital.erp.fiscal.mapper.FiscalMapper;
import br.com.cactusdigital.erp.fiscal.repository.NotaFiscalEletronicaRepository;
import br.com.cactusdigital.erp.fiscal.repository.NotaFiscalEletronicaXmlRepository;
import br.com.cactusdigital.erp.fiscal.sefaz.EmissorNfe;
import br.com.cactusdigital.erp.fiscal.sefaz.EventosNfe;
import br.com.cactusdigital.erp.fiscal.sefaz.TravaSomenteHomologacao;
import br.com.cactusdigital.erp.fiscal.sefaz.RetornoEventoSefaz;
import br.com.cactusdigital.erp.fiscal.sefaz.FalhaComunicacaoSefazException;
import br.com.cactusdigital.erp.fiscal.sefaz.RetornoSefazNfe;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.hibernate.Hibernate;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Compõe e emite uma NF-e a partir de uma {@code VendaCabecalho} (vendas-service, Fase 7)
 * já {@code CONFIRMADA}. Máquina de estados: {@code RASCUNHO} (composta, ainda não
 * enviada) → (emitir) → {@code AUTORIZADA}/{@code DENEGADA}/{@code REJEITADA} (retorno
 * real da SEFAZ, transmitida direto pelo {@link EmissorNfe}, sem ACBr Monitor) ou {@code ERRO}
 * (falha de transporte/comunicação — não é o mesmo que uma rejeição fiscal).
 * <p>
 * <b>Composição orquestrada via {@link SagaOrchestrator} (terceira aplicação do padrão,
 * ver Javadoc lá)</b>: {@link #gerarDeVenda} reserva o número da NF-e ANTES de montar os
 * itens — se a montagem de algum item falhar depois (produto não encontrado, falha de
 * comunicação), o número já foi reservado (mutação remota, em transação própria do
 * cadastro-base-service) e ficaria "queimado" sem nenhuma nota associada, sem nenhum
 * rastro além de um log — era exatamente esse o gap registrado no BACKLOG.md
 * ("numeração de NF-e pode pular"). A compensação aqui é DELIBERADAMENTE diferente das
 * duas aplicações anteriores (vendas-service/gestao-compras-service): NÃO tenta devolver/
 * decrementar o número reservado (ver Javadoc de {@code cadastro-base-service.NumeroFiscalPulado}
 * pro porquê disso ser arriscado — risco de colisão com reserva concorrente, e a
 * legislação já exige inutilização formal, não reuso silencioso) — em vez disso, registra
 * o gap como consultável ({@code CadastroClient#registrarNumeroNfePulado}), transformando
 * uma perda silenciosa em um registro auditável tanto no {@code fiscal-service}
 * (`SagaExecucao`) quanto no {@code cadastro-base-service} (`NumeroFiscalPulado`).
 * <p>
 * <b>Cancelamento</b> ({@link #cancelar}, evento 110111) só de nota {@code AUTORIZADA}; o prazo é
 * decidido pela SEFAZ (24h na regra geral, extemporâneo em algumas UFs). Carta de correção
 * ainda não foi construída
 * ainda; registrado no CLAUDE.md como próximo passo, não improvisado aqui.
 */
@Service
@RequiredArgsConstructor
public class NotaFiscalEletronicaService {

    private final NotaFiscalEletronicaRepository repository;
    private final VendaClient vendaClient;
    private final br.com.cactusdigital.erp.fiscal.client.LojaVirtualClient lojaVirtualClient;
    private final CadastroClient cadastroClient;
    private final NotaFiscalEletronicaXmlRepository xmlRepository;
    private final FaturaNfeService faturaNfe;
    private final EmissorNfe emissorNfe;
    private final EventosNfe eventosNfe;
    private final TravaSomenteHomologacao travaHomologacao;

    private static final Logger log = LoggerFactory.getLogger(NotaFiscalEletronicaService.class);
    private final SagaOrchestrator sagaOrchestrator;
    private final SagaAuditoriaService sagaAuditoriaService;
    private final FiscalMapper mapper;
    private final CalculadoraIbsCbs calculadoraIbsCbs;
    private final SimplesNacionalIbsCbs simplesNacional;
    private final VigenciaPisCofins vigenciaPisCofins;
    private final RegrasEmissaoIbsCbs regrasEmissaoIbsCbs;
    private final TributacaoIcmsNfe tributacaoIcms;
    private final DestinatarioNfe destinatarioNfe;
    private final Transmissoes transmissoes;
    private final br.com.cactusdigital.erp.fiscal.repository.MdfeCabecalhoRepository mdfeRepository;

    /** CRT do emitente que exige IBS/CBS na NF-e hoje (NT 2025.002-RTC: obrigatório para o Regime Normal desde
     * 03/08/2026; Simples Nacional/MEI aguardam NT futura e seguem sem o grupo). */
    private static final String CRT_REGIME_NORMAL = "3";
    /** Nova NF-e para a venda só quando todas as anteriores estão nestes estados (sem efeito fiscal vigente). */
    private static final Set<SituacaoNotaFiscal> SITUACOES_QUE_LIBERAM_NOVA_NOTA = EnumSet.of(SituacaoNotaFiscal.CANCELADA, SituacaoNotaFiscal.REJEITADA);
    private static final String CSTAT_DUPLICIDADE_EVENTO = "573";
    private static final String CSTAT_CANCELAMENTO_EXTEMPORANEO = "155";

    /** "Ano de emissão" das alíquotas de IBS/CBS é o do horário oficial de Brasília. */
    private static final ZoneId FUSO_BRASILIA = ZoneId.of("America/Sao_Paulo");

    @Transactional(readOnly = true)
    public boolean temDevolucao(Long vendaId) {
        return repository.existsByVendaIdAndNotaOrigemIdIsNotNullAndSituacaoIn(vendaId,
                java.util.List.of(SituacaoNotaFiscal.AUTORIZADA, SituacaoNotaFiscal.ERRO, SituacaoNotaFiscal.ENVIADA));
    }

    @Transactional(readOnly = true)
    public Page<NotaFiscalEletronicaResponse> listar(SituacaoNotaFiscal situacao, Long empresaId, Pageable pageable) {
        Page<NotaFiscalEletronica> pagina = repository.filtrar(situacao, empresaId, pageable);
        return PaginatedFetchSupport.comColecoesCarregadas(
                pagina, NotaFiscalEletronica::getId, repository::buscarComItens, mapper::toResponse);
    }

    /** Só antes da transmissão: em ERRO a SEFAZ pode já ter o XML anterior, que não pode mudar. */
    @Transactional
    public NotaFiscalEletronicaResponse informarTransporte(Long id, br.com.cactusdigital.erp.fiscal.dto.DadosTransporteNfeRequest request) {
        repository.buscarParaAtualizar(id);
        NotaFiscalEletronica nota = buscarEntidade(id);
        Transmissoes.exigirLivre(nota);
        if (nota.getSituacao() != SituacaoNotaFiscal.RASCUNHO && nota.getSituacao() != SituacaoNotaFiscal.REJEITADA) {
            throw new ConflictException(FiscalErrorCode.NOTA_FISCAL_SITUACAO_INVALIDA);
        }
        nota.setDataSaida(request.dataSaida());
        nota.setVolumesQuantidade(request.volumesQuantidade());
        String especie = request.volumesEspecie();
        nota.setVolumesEspecie(especie == null || especie.isBlank() ? null : especie.strip());
        nota.setPesoLiquido(request.pesoLiquido());
        nota.setPesoBruto(request.pesoBruto());
        return mapper.toResponse(nota);
    }

    @Transactional(readOnly = true)
    public NotaFiscalEletronicaResponse buscarPorId(Long id) {
        return mapper.toResponse(buscarEntidade(id));
    }

    /**
     * Compõe a NF-e (RASCUNHO) a partir da Venda — busca venda (vendas-service) +
     * cliente/produtos/empresa/configuração fiscal/transportadora (cadastro-base-service),
     * resolve tributação a partir do "resolvido padrão" já cacheado em cada
     * {@code Produto} (Fase 1b). Orquestra, via {@link SagaOrchestrator}, a reserva do
     * número da NF-e seguida da montagem de cada item — ver Javadoc da classe pro porquê
     * e pro que a compensação faz de diferente aqui (registra o gap, não tenta reverter o
     * número). Não transmite nada ainda — isso só acontece em {@link #emitir}.
     */
    public NotaFiscalEletronicaResponse gerarDeVenda(Long vendaId) {
        if (repository.existsByVendaIdAndSituacaoNotIn(vendaId, SITUACOES_QUE_LIBERAM_NOVA_NOTA)) {
            throw new ConflictException(FiscalErrorCode.VENDA_JA_TEM_NOTA_FISCAL);
        }

        VendaClienteDTO venda = vendaClient.buscarVenda(vendaId);
        if (!"CONFIRMADA".equals(venda.situacao())) {
            throw new BusinessException(FiscalErrorCode.VENDA_SITUACAO_INVALIDA_PARA_NOTA_FISCAL);
        }

        // Validação de existência de cliente/transportadora acontece por efeito colateral
        // de CadastroClient (lança FALHA_INTEGRACAO_CADASTRO se não existirem) — dado de
        // fato é buscado de novo em emitir(), pra garantir informação fresca no momento
        // real da emissão (cliente pode ter sido editado nesse meio-tempo).
        ClienteFiscalDTO cliente = cadastroClient.buscarCliente(venda.clienteId());
        if (venda.transportadoraId() != null) {
            cadastroClient.buscarTransportadora(venda.transportadoraId());
        }

        // Produtos e IBS/CBS são lidos e validados ANTES de reservar o número da NF-e: um produto inexistente
        // ou sem classificação de IBS/CBS (obrigatória no Regime Normal) é recusado sem queimar numeração.
        Map<Long, ProdutoFiscalDTO> produtos = new LinkedHashMap<>();
        for (VendaItemClienteDTO itemVenda : venda.itens()) {
            produtos.computeIfAbsent(itemVenda.produtoId(), cadastroClient::buscarProduto);
        }
        EmpresaFiscalDTO emitente = cadastroClient.buscarEmpresa(venda.empresaId());
        boolean regimeNormal = CRT_REGIME_NORMAL.equals(emitente.crt());
        // Regra completa do motor (interestadual, ST, redução, crédito SN): também lida antes de reservar o número.
        Map<Long, RegraItem> regras = regrasTributarias(venda.empresaId(), emitente, cliente, produtos.values());
        LocalDate hoje = LocalDate.now(FUSO_BRASILIA);
        simplesNacional.verificar(emitente.crt(), hoje, produtos.values().stream().map(ProdutoFiscalDTO::ncmCodigo).toList());
        boolean classifica = regimeNormal || simplesNacional.ativo(emitente.crt(), hoje);
        boolean calcula = regimeNormal || simplesNacional.calculaGrupoRegular(emitente.crt(), hoje);
        Map<String, ClassificacaoIbsCbsDTO> classificacoes = classifica ? validarIbsCbs(produtos.values()) : Map.of();
        AliquotaIbsCbsDTO aliquotas = calcula ? cadastroClient.buscarAliquotasIbsCbs(hoje) : null;
        ExtensoesIbsCbs extensoes = calcula ? extensoesIbsCbs(classificacoes.values()) : ExtensoesIbsCbs.NENHUMA;

        NotaFiscalEletronica nota = NotaFiscalEletronica.builder()
                .vendaId(venda.id())
                .empresaId(venda.empresaId())
                .clienteId(venda.clienteId())
                .transportadoraId(venda.transportadoraId())
                .valorTotal(venda.valorTotal())
                .situacao(SituacaoNotaFiscal.RASCUNHO)
                .build();

        sagaOrchestrator.executar("GERAR_NOTA_FISCAL_ELETRONICA", nota,
                construirPassosComposicao(nota, venda, produtos, regras, classificacoes, aliquotas, extensoes, emitente.crt()), new NotaFiscalSagaAuditor(sagaAuditoriaService));
        nota.setValorTotal(nota.getValorTotal().add(nota.getItens().stream()
                .map(i -> i.getValorSt() == null ? BigDecimal.ZERO : i.getValorSt()).reduce(BigDecimal.ZERO, BigDecimal::add)));
        calculadoraIbsCbs.totalizar(nota);

        return mapper.toResponse(repository.save(nota));
    }

    private List<SagaStep<NotaFiscalEletronica>> construirPassosComposicao(NotaFiscalEletronica nota, VendaClienteDTO venda,
            Map<Long, ProdutoFiscalDTO> produtos, Map<Long, RegraItem> regras,
            Map<String, ClassificacaoIbsCbsDTO> classificacoes, AliquotaIbsCbsDTO aliquotas,
            ExtensoesIbsCbs extensoes, String crt) {
        List<SagaStep<NotaFiscalEletronica>> passos = new ArrayList<>();
        passos.add(new SagaStep<NotaFiscalEletronica>() {
            @Override
            public String nome() {
                return "reservar-numero-nfe";
            }

            @Override
            public void executar(NotaFiscalEletronica n) {
                EmpresaConfiguracaoFiscalDTO configFiscal = cadastroClient.reservarProximoNumeroNfe(venda.empresaId());
                n.setSerie(configFiscal.serieNfe());
                n.setNumero(configFiscal.proximoNumeroNfe());
                n.setAmbiente("PRODUCAO".equalsIgnoreCase(configFiscal.ambienteFiscal()) ? AmbienteFiscal.PRODUCAO : AmbienteFiscal.HOMOLOGACAO);
            }

            @Override
            public void compensar(NotaFiscalEletronica n) {
                cadastroClient.registrarNumeroNfePulado(venda.empresaId(), n.getSerie(), n.getNumero(),
                        "Falha ao montar a NF-e da venda #" + venda.id() + " após reservar o número (compensação de saga)");
            }
        });

        int numeroItem = 1;
        for (VendaItemClienteDTO itemVenda : venda.itens()) {
            int numeroItemFinal = numeroItem++;
            passos.add(new SagaStep<NotaFiscalEletronica>() {
                @Override
                public String nome() {
                    return "montar-item-" + numeroItemFinal;
                }

                @Override
                public void executar(NotaFiscalEletronica n) {
                    ProdutoFiscalDTO produto = produtos.get(itemVenda.produtoId());
                    NotaFiscalEletronicaItem item = montarItem(n, numeroItemFinal, itemVenda, produto);
                    RegraItem regra = regras.get(produto.id());
                    if (regra != null) {
                        aplicarRegra(item, regra);
                    }
                    if (aliquotas != null) {
                        calculadoraIbsCbs.calcularItem(item, classificacoes.get(produto.classificacaoIbsCbsPadrao()), aliquotas, extensoes);
                    }
                    LocalDate hoje = LocalDate.now(FUSO_BRASILIA);
                    if (simplesNacional.ativo(crt, hoje)) {
                        simplesNacional.aplicar(item, classificacoes.get(produto.classificacaoIbsCbsPadrao()), crt, hoje);
                    }
                    n.getItens().add(item);
                }
            });
        }
        return passos;
    }

    record RegraItem(TributacaoIcmsNfe.Contexto contexto, TributacaoResolvidaDTO tributacao) {
    }

    /**
     * Produtos que precisam da regra resolvida por UF: todos na operação interestadual; na interna, só os de CST/CSOSN
     * que o "resolvido padrão" do produto não descreve por inteiro. Operação fiscal vem da configuração da empresa.
     */
    Map<Long, RegraItem> regrasTributarias(Long empresaId, EmpresaFiscalDTO emitente, ClienteFiscalDTO cliente,
                                                   Iterable<ProdutoFiscalDTO> produtos) {
        String uf = cliente == null || cliente.enderecos() == null ? null : cliente.enderecos().stream()
                .filter(e -> e.codigoIbgeMunicipio() != null).map(e -> e.uf()).findFirst().orElse(null);
        boolean interestadual = uf != null && emitente.uf() != null && !emitente.uf().equalsIgnoreCase(uf);
        boolean naoContribuinte = cliente == null || !cliente.contribuinteIcms();
        Map<Long, RegraItem> regras = new HashMap<>();
        EmpresaConfiguracaoFiscalDTO configuracao = null;
        for (ProdutoFiscalDTO produto : produtos) {
            if (!interestadual && !TributacaoIcmsNfe.exigeRegraCompleta(codigoSemPrefixo(produto.cstIcmsPadrao(), "CST_"),
                    codigoSemPrefixo(produto.csosnPadrao(), "CSOSN_"))) {
                continue;
            }
            if (configuracao == null) {
                configuracao = cadastroClient.buscarConfiguracaoFiscal(empresaId);
            }
            Long operacao = !interestadual ? configuracao.operacaoFiscalVendaId()
                    : naoContribuinte ? configuracao.operacaoFiscalInterestadualNaoContribuinteId()
                    : configuracao.operacaoFiscalInterestadualId();
            if (operacao == null) {
                throw new BusinessException(FiscalErrorCode.TRIBUTACAO_NAO_CONFIGURADA,
                        "Configure na empresa a operação fiscal de " + (!interestadual ? "venda interna"
                                : naoContribuinte ? "venda interestadual a não contribuinte" : "venda interestadual a contribuinte"));
            }
            if (produto.grupoTributarioId() == null) {
                throw new BusinessException(FiscalErrorCode.TRIBUTACAO_NAO_CONFIGURADA,
                        "Produto #" + produto.id() + " (" + produto.nome() + ") sem grupo tributário");
            }
            String destino = (interestadual ? uf : emitente.uf()).toUpperCase();
            regras.put(produto.id(), new RegraItem(
                    new TributacaoIcmsNfe.Contexto(interestadual, naoContribuinte, emitente.crt(), configuracao.percentualCreditoSn()),
                    cadastroClient.resolverTributacao(produto.grupoTributarioId(), operacao, destino)));
        }
        return regras;
    }

    /**
     * Transmite a NF-e à SEFAZ via {@link EmissorNfe}. Aceita {@code RASCUNHO}, {@code REJEITADA} (corrigido o cadastro,
     * o mesmo número é reenviado — rejeição não consome numeração) e {@code ERRO}.
     * <p>
     * Resultado fiscal (autorizada/denegada/rejeitada) é sempre persistido, nunca vira exceção. Falha de comunicação vira
     * {@code ERRO} com a chave de acesso gravada; na retransmissão a data de emissão original é mantida, para o documento
     * sair idêntico e uma eventual autorização perdida ser reconciliada pela duplicidade (ver {@code SefazEmissorNfe}).
     * Erro de montagem, certificado ou ambiente lança 422 e desfaz tudo: nada foi enviado, a nota continua como estava.
     */
    public NotaFiscalEletronicaResponse emitir(Long id) {
        NotaFiscalEletronica emitida = transmissoes.emitir(() -> travar(id),
                EnumSet.of(SituacaoNotaFiscal.RASCUNHO, SituacaoNotaFiscal.ERRO, SituacaoNotaFiscal.REJEITADA),
                repository::save, nota -> {
                    EmpresaFiscalDTO emitente = cadastroClient.buscarEmpresa(nota.getEmpresaId());
                    ClienteFiscalDTO destinatario = destinatarioNfe.resolver(nota);
                    ClienteFiscalDTO transportadora = nota.getTransportadoraId() != null
                            ? cadastroClient.buscarTransportadora(nota.getTransportadoraId())
                            : null;
                    EmpresaConfiguracaoFiscalDTO configuracao = cadastroClient.buscarConfiguracaoFiscal(nota.getEmpresaId());
                    // A devolução repete a tributação (e as alíquotas) da nota de origem.
                    if (nota.getNotaOrigemId() == null) {
                        LocalDate emissao = LocalDate.ofInstant(nota.getDataEmissao(), FUSO_BRASILIA);
                        nota.getItens().forEach(simplesNacional::limpar);
                        if (!vigenciaPisCofins.vigente(emissao)) {
                            // Rascunho composto antes do fim do PIS/Cofins e transmitido depois.
                            nota.getItens().forEach(NotaFiscalEletronicaService::limparPisCofins);
                        }
                        if (CRT_REGIME_NORMAL.equals(emitente.crt()) || simplesNacional.ativo(emitente.crt(), emissao)) {
                            recalcularIbsCbs(nota, emitente.crt());
                        }
                    }
                    travaHomologacao.verificar(configuracao, nota.getAmbiente());
                    VendaClienteDTO venda = nota.getVendaId() != null && nota.getNotaOrigemId() == null
                            ? vendaClient.buscarVenda(nota.getVendaId()) : null;
                    String meioPagamento = codigoMeioPagamento(nota, venda);
                    nota.setDuplicatas(faturaNfe.duplicatas(venda));
                    return () -> {
                        try {
                            RetornoSefazNfe retorno = emissorNfe.autorizar(nota, emitente, destinatario, transportadora,
                                    configuracao, meioPagamento);
                            return atual -> aplicarRetorno(atual, retorno);
                        } catch (FalhaComunicacaoSefazException ex) {
                            return atual -> {
                                atual.setSituacao(SituacaoNotaFiscal.ERRO);
                                atual.setChaveAcesso(ex.getChaveAcesso());
                                atual.setCodigoStatusSefaz(null);
                                atual.setMensagemSefaz(truncar(ex.getMessage(), 500));
                            };
                        }
                    };
                });
        return mapper.toResponse(emitida);
    }

    /** Trava a linha e carrega o que é usado fora da transação. */
    private NotaFiscalEletronica travar(Long id) {
        repository.buscarParaAtualizar(id);
        NotaFiscalEletronica nota = buscarEntidade(id);
        Hibernate.initialize(nota.getItens());
        return nota;
    }

    /** {@code tPag} da forma de pagamento da venda de origem; {@code null} (vira 99 no documento) quando não há venda ou forma. */
    private String codigoMeioPagamento(NotaFiscalEletronica nota, VendaClienteDTO venda) {
        if (nota.getNotaOrigemId() != null) {
            return "90"; // sem pagamento
        }
        if (nota.getPedidoId() != null) {
            return NfceIniBuilder.codigoMeioPagamento(lojaVirtualClient.buscarPedido(nota.getPedidoId()).formaPagamento());
        }
        if (venda == null) {
            return null;
        }
        Long formaPagamentoId = venda.formaPagamentoId();
        return formaPagamentoId == null ? null : cadastroClient.buscarFormaPagamento(formaPagamentoId).codigoPagamentoNfce();
    }

    /**
     * Cancela uma NF-e {@code AUTORIZADA} na SEFAZ (evento 110111). Rejeição (ex.: 501, prazo expirado) volta como 422
     * com o cStat e o motivo, e falha de comunicação como 502 — nos dois casos a nota continua {@code AUTORIZADA} e
     * válida, nada é alterado. Homologado (135/155), a nota vira {@code CANCELADA} e o {@code procEventoNFe} é guardado
     * junto do {@code nfeProc}.
     */
    public NotaFiscalEletronicaResponse cancelar(Long id, CancelarNotaFiscalRequest request) {
        NotaFiscalEletronica cancelada = transmissoes.evento(() -> travar(id), nota -> {
            if (nota.getSituacao() != SituacaoNotaFiscal.AUTORIZADA) {
                throw new ConflictException(FiscalErrorCode.NOTA_FISCAL_SITUACAO_INVALIDA, "Só NF-e AUTORIZADA pode ser cancelada (situação atual: " + nota.getSituacao() + ")");
            }
            if (!repository.buscarDevolucoesAtivas(id).isEmpty()) {
                throw new ConflictException(FiscalErrorCode.NOTA_FISCAL_SITUACAO_INVALIDA,
                        "NF-e com devolução emitida ou em rascunho não pode ser cancelada");
            }
            if (!mdfeRepository.buscarNfeIdsJaVinculados(java.util.List.of(id)).isEmpty()) {
                throw new ConflictException(FiscalErrorCode.NFE_VINCULADA_A_MDFE);
            }
        }, nota -> {
            RetornoEventoSefaz homologado = enviarCancelamento(nota, request.justificativa());
            return atual -> registrarCancelamento(atual, homologado, request.justificativa());
        });
        return mapper.toResponse(cancelada);
    }

    /** Só devolve retorno homologado; 573 (já registrado, resposta anterior perdida) é reconciliado pela consulta. */
    private RetornoEventoSefaz enviarCancelamento(NotaFiscalEletronica nota, String justificativa) {
        EmpresaFiscalDTO emitente = cadastroClient.buscarEmpresa(nota.getEmpresaId());
        EmpresaConfiguracaoFiscalDTO configuracao = cadastroClient.buscarConfiguracaoFiscal(nota.getEmpresaId());

        travaHomologacao.verificar(configuracao, nota.getAmbiente());
        RetornoEventoSefaz retorno;
        try {
            retorno = eventosNfe.cancelar(nota, emitente, configuracao, justificativa);
        } catch (FalhaComunicacaoSefazException ex) {
            throw new BusinessException(FiscalErrorCode.FALHA_COMUNICACAO_SEFAZ, ex.getMessage());
        }
        if (!retorno.homologado() && CSTAT_DUPLICIDADE_EVENTO.equals(retorno.codigoStatus())) {
            // 573: o evento já está registrado (resposta anterior perdida) — a consulta da chave confirma e traz o protocolo.
            try {
                RetornoEventoSefaz consulta = eventosNfe.consultarCancelamento(nota, emitente, configuracao);
                if (consulta.homologado()) {
                    log.info("NF-e #{}: cancelamento já registrado na SEFAZ (573), reconciliado pela consulta", nota.getId());
                    retorno = consulta;
                }
            } catch (FalhaComunicacaoSefazException ex) {
                throw new BusinessException(FiscalErrorCode.FALHA_COMUNICACAO_SEFAZ, ex.getMessage());
            }
        }
        if (!retorno.homologado()) {
            throw new BusinessException(FiscalErrorCode.SEFAZ_REJEITOU_DOCUMENTO,
                    "Cancelamento rejeitado pela SEFAZ: " + retorno.codigoStatus() + " - " + retorno.motivo());
        }
        return retorno;
    }

    private void registrarCancelamento(NotaFiscalEletronica nota, RetornoEventoSefaz retorno, String justificativa) {
        nota.setSituacao(SituacaoNotaFiscal.CANCELADA);
        nota.setProtocoloCancelamento(retorno.protocolo());
        nota.setDataCancelamento(retorno.dataRegistro());
        nota.setJustificativaCancelamento(justificativa);
        nota.setCodigoStatusSefaz(retorno.codigoStatus());
        nota.setMensagemSefaz(truncar(retorno.codigoStatus() + " - " + retorno.motivo(), 500));
        nota.setIntegradoEm(null); // o título de ICMS-ST precisa ser cancelado junto
        if (CSTAT_CANCELAMENTO_EXTEMPORANEO.equals(retorno.codigoStatus())) {
            nota.setAvisoSefaz(truncar("Cancelamento homologado fora do prazo (cStat 155): " + retorno.motivo()
                    + ". Verifique a obrigação de ajustes fiscais/escrituração.", 500));
        }
        if (retorno.xml() != null) {
            xmlRepository.findById(nota.getId()).ifPresentOrElse(
                    xml -> xml.registrarCancelamento(retorno.xml()),
                    () -> log.warn("NF-e #{} cancelada (protocolo {}) sem nfeProc guardado para anexar o evento", nota.getId(), retorno.protocolo()));
        }
    }

    /** Como {@link #buscarXmlProcessado}, sem lançar (exceção aqui marcaria a transação de quem chama para rollback). */
    @Transactional(readOnly = true)
    public Optional<String> xmlProcessadoSeHouver(Long id) {
        return xmlRepository.findById(id).map(NotaFiscalEletronicaXml::getXmlProcessado);
    }

    /** {@code nfeProc} da nota autorizada/denegada — o documento fiscal de fato, guarda obrigatória por 5 anos. */
    @Transactional(readOnly = true)
    public String buscarXmlProcessado(Long id) {
        buscarEntidade(id);
        return xmlRepository.findById(id)
                .map(NotaFiscalEletronicaXml::getXmlProcessado)
                .orElseThrow(() -> new BusinessException(FiscalErrorCode.XML_NAO_DISPONIVEL));
    }

    private void aplicarRetorno(NotaFiscalEletronica nota, RetornoSefazNfe retorno) {
        nota.setChaveAcesso(retorno.chaveAcesso());
        nota.setCodigoStatusSefaz(retorno.codigoStatus());
        nota.setMensagemSefaz(truncar(retorno.codigoStatus() + " - " + retorno.motivo(), 500));
        nota.setProtocoloAutorizacao(retorno.protocolo());
        nota.setSituacao(switch (retorno.resultado()) {
            case AUTORIZADA -> SituacaoNotaFiscal.AUTORIZADA;
            case DENEGADA -> SituacaoNotaFiscal.DENEGADA;
            case REJEITADA -> SituacaoNotaFiscal.REJEITADA;
        });
        if (retorno.xmlProcessado() != null) {
            xmlRepository.save(new NotaFiscalEletronicaXml(nota.getId(), retorno.xmlProcessado()));
        }
    }

    /**
     * Toda classificação de IBS/CBS dos produtos, já validada: produto sem classificação (o "resolvido padrão" não
     * foi recalculado, ou a célula tributária não tem IBS/CBS) e classificação que o ERP ainda não emite são
     * recusados aqui — o IBS/CBS é obrigatório por lei na NF-e do Regime Normal, emitir sem ele seria emitir errado.
     */
    Map<String, ClassificacaoIbsCbsDTO> validarIbsCbs(Iterable<ProdutoFiscalDTO> produtos) {
        Map<String, ClassificacaoIbsCbsDTO> classificacoes = new HashMap<>();
        for (ProdutoFiscalDTO produto : produtos) {
            String codigo = produto.classificacaoIbsCbsPadrao();
            if (codigo == null) {
                throw new BusinessException(FiscalErrorCode.PRODUTO_SEM_CLASSIFICACAO_IBS_CBS,
                        "Produto #" + produto.id() + " (" + produto.nome() + ") sem classificação de IBS/CBS: configure o cClassTrib na "
                                + "configuração tributária do grupo do produto e recalcule a tributação padrão dele");
            }
            ClassificacaoIbsCbsDTO classificacao = classificacoes.computeIfAbsent(codigo, cadastroClient::buscarClassificacaoIbsCbs);
            regrasEmissaoIbsCbs.motivoRecusa(classificacao).ifPresent(motivo -> {
                throw new BusinessException(FiscalErrorCode.CLASSIFICACAO_IBS_CBS_NAO_SUPORTADA,
                        "Produto #" + produto.id() + ", cClassTrib " + codigo + ": " + motivo);
            });
        }
        return classificacoes;
    }

    /** Parâmetros dos CST com grupos próprios: a classificação do gTribRegular (buscada e validada) e o pDif configurado. */
    ExtensoesIbsCbs extensoesIbsCbs(Iterable<ClassificacaoIbsCbsDTO> classificacoes) {
        ClassificacaoIbsCbsDTO regular = null;
        for (ClassificacaoIbsCbsDTO classificacao : classificacoes) {
            if (classificacao.tributacaoRegular()) {
                regular = cadastroClient.buscarClassificacaoIbsCbs(regrasEmissaoIbsCbs.codigoClassificacaoRegular());
                regrasEmissaoIbsCbs.motivoRecusaRegular(regular).ifPresent(motivo -> {
                    throw new BusinessException(FiscalErrorCode.CLASSIFICACAO_IBS_CBS_NAO_SUPORTADA, motivo);
                });
                break;
            }
        }
        return regrasEmissaoIbsCbs.extensoes(regular);
    }

    /** Refaz o IBS/CBS com as alíquotas do ano da emissão (um rascunho composto em dezembro pode ser emitido em janeiro). */
    private static void limparPisCofins(NotaFiscalEletronicaItem item) {
        item.setCstPis(null);
        item.setAliquotaPis(null);
        item.setValorPis(null);
        item.setCstCofins(null);
        item.setAliquotaCofins(null);
        item.setValorCofins(null);
    }

    private void recalcularIbsCbs(NotaFiscalEletronica nota, String crt) {
        LocalDate emissao = LocalDate.ofInstant(nota.getDataEmissao(), FUSO_BRASILIA);
        boolean calcula = CRT_REGIME_NORMAL.equals(crt) || simplesNacional.calculaGrupoRegular(crt, emissao);
        AliquotaIbsCbsDTO aliquotas = calcula ? cadastroClient.buscarAliquotasIbsCbs(emissao) : null;
        Map<String, ClassificacaoIbsCbsDTO> classificacoes = new HashMap<>();
        for (NotaFiscalEletronicaItem item : nota.getItens()) {
            if (item.getClassificacaoIbsCbs() == null) {
                throw new BusinessException(FiscalErrorCode.PRODUTO_SEM_CLASSIFICACAO_IBS_CBS,
                        "Item " + item.getNumeroItem() + " da NF-e sem classificação de IBS/CBS (rascunho composto antes da obrigatoriedade): "
                                + "gere a NF-e de novo a partir da venda");
            }
            ClassificacaoIbsCbsDTO classificacao = classificacoes.computeIfAbsent(item.getClassificacaoIbsCbs(), cadastroClient::buscarClassificacaoIbsCbs);
            // As regras podem ter mudado entre compor o rascunho e emitir (ex.: CST estendidos desligados): revalida aqui.
            regrasEmissaoIbsCbs.motivoRecusa(classificacao).ifPresent(motivo -> {
                throw new BusinessException(FiscalErrorCode.CLASSIFICACAO_IBS_CBS_NAO_SUPORTADA,
                        "Item " + item.getNumeroItem() + ", cClassTrib " + classificacao.codigo() + ": " + motivo);
            });
        }
        ExtensoesIbsCbs extensoes = calcula ? extensoesIbsCbs(classificacoes.values()) : ExtensoesIbsCbs.NENHUMA;
        for (NotaFiscalEletronicaItem item : nota.getItens()) {
            ClassificacaoIbsCbsDTO classificacao = classificacoes.get(item.getClassificacaoIbsCbs());
            if (calcula) {
                calculadoraIbsCbs.calcularItem(item, classificacao, aliquotas, extensoes);
            } else {
                calculadoraIbsCbs.limparCalculo(item);
            }
            simplesNacional.aplicar(item, classificacao, crt, emissao);
        }
        calculadoraIbsCbs.totalizar(nota);
    }

    void aplicarRegra(NotaFiscalEletronicaItem item, RegraItem regra) {
        tributacaoIcms.aplicar(item, regra.contexto(), regra.tributacao());
    }

    private NotaFiscalEletronicaItem montarItem(NotaFiscalEletronica nota, int numeroItem, VendaItemClienteDTO itemVenda, ProdutoFiscalDTO produto) {
        return montarItem(nota, numeroItem, itemVenda, produto, null);
    }

    /** {@code frete}: rateado no item, entra na base de ICMS/PIS/COFINS (só na NF-e de pedido da loja). */
    NotaFiscalEletronicaItem montarItem(NotaFiscalEletronica nota, int numeroItem, VendaItemClienteDTO itemVenda,
                                        ProdutoFiscalDTO produto, BigDecimal frete) {
        BigDecimal base = frete == null ? itemVenda.valorTotal() : itemVenda.valorTotal().add(frete);
        BigDecimal aliquotaIcms = produto.aliquotaIcmsPadrao();
        BigDecimal valorBaseIcms = base;
        // Só o CST 00 destaca ICMS por este caminho (os demais destaques vêm de TributacaoIcmsNfe).
        BigDecimal valorIcms = aliquotaIcms != null && "00".equals(codigoSemPrefixo(produto.cstIcmsPadrao(), "CST_"))
                ? valorBaseIcms.multiply(aliquotaIcms).divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP)
                : null;
        boolean pisCofins = vigenciaPisCofins.vigente(nota.getDataEmissao() != null
                ? LocalDate.ofInstant(nota.getDataEmissao(), FUSO_BRASILIA) : LocalDate.now(FUSO_BRASILIA));
        BigDecimal aliquotaPis = pisCofins ? produto.aliquotaPisPadrao() : null;
        BigDecimal valorPis = aliquotaPis != null
                ? base.multiply(aliquotaPis).divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP)
                : null;
        BigDecimal aliquotaCofins = pisCofins ? produto.aliquotaCofinsPadrao() : null;
        BigDecimal valorCofins = aliquotaCofins != null
                ? base.multiply(aliquotaCofins).divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP)
                : null;

        return NotaFiscalEletronicaItem.builder()
                .notaFiscal(nota)
                .numeroItem(numeroItem)
                .produtoId(produto.id())
                .descricao(produto.descricaoPdv() != null ? produto.descricaoPdv() : produto.nome())
                .gtin(produto.gtin())
                .ncm(produto.ncmCodigo())
                .cest(produto.cestCodigo())
                .unidade(produto.produtoUnidadeSigla())
                .quantidade(itemVenda.quantidade())
                .valorUnitario(itemVenda.valorUnitario())
                .valorTotal(itemVenda.valorTotal())
                .valorDesconto(itemVenda.valorDesconto())
                .valorFrete(frete)
                .cstIcms(codigoSemPrefixo(produto.cstIcmsPadrao(), "CST_"))
                .csosn(codigoSemPrefixo(produto.csosnPadrao(), "CSOSN_"))
                .aliquotaIcms(aliquotaIcms)
                .valorBaseIcms(valorBaseIcms)
                .valorIcms(valorIcms)
                .aliquotaPis(aliquotaPis)
                .valorPis(valorPis)
                .aliquotaCofins(aliquotaCofins)
                .valorCofins(valorCofins)
                .build();
    }

    /**
     * {@code ProdutoResponse.cstIcmsPadrao}/{@code csosnPadrao} (cadastro-base-service)
     * são tipados como o enum Java {@code CstIcms}/{@code Csosn} — Jackson serializa
     * como o <b>nome</b> da constante ({@code "CST_60"}, {@code "CSOSN_101"}), não o
     * {@code codigo()} de fato ({@code "60"}, {@code "101"}) que a NF-e/ACBr esperam.
     * Achado real ao validar ao vivo (2026-09-03): sem isso, o valor ("CST_60") nem
     * cabia na coluna {@code VARCHAR(3)} — corrigido tirando o prefixo aqui, não
     * alargando a coluna, porque o valor certo pra persistir/emitir é mesmo só o código.
     */
    private String codigoSemPrefixo(String valorEnum, String prefixo) {
        if (valorEnum == null) {
            return null;
        }
        return valorEnum.startsWith(prefixo) ? valorEnum.substring(prefixo.length()) : valorEnum;
    }

    private String truncar(String texto, int max) {
        if (texto == null) {
            return null;
        }
        return texto.length() <= max ? texto : texto.substring(0, max);
    }

    NotaFiscalEletronica buscarEntidade(Long id) {
        return repository.findById(id).orElseThrow(() -> NotFoundException.of("Nota fiscal eletrônica", id));
    }
}
