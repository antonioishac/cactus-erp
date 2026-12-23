package br.com.cactusdigital.erp.agentes.service;

import br.com.cactusdigital.erp.agentes.cliente.CadastroBaseClient;
import br.com.cactusdigital.erp.agentes.cliente.ProdutoQualidade;
import br.com.cactusdigital.erp.agentes.cliente.ReferenciaCadastro;
import br.com.cactusdigital.erp.agentes.config.QualidadeCadastroProperties;
import br.com.cactusdigital.erp.agentes.dto.QualidadeRodadaResponse;
import br.com.cactusdigital.erp.agentes.dto.QualidadeSugestaoResponse;
import br.com.cactusdigital.erp.agentes.entity.AgenteEmpresa;
import br.com.cactusdigital.erp.agentes.entity.AgenteExecucao;
import br.com.cactusdigital.erp.agentes.entity.OrigemExecucao;
import br.com.cactusdigital.erp.agentes.entity.QualidadeSugestao;
import br.com.cactusdigital.erp.agentes.entity.SituacaoExecucao;
import br.com.cactusdigital.erp.agentes.entity.SituacaoSugestao;
import br.com.cactusdigital.erp.agentes.exception.AgentesErrorCode;
import br.com.cactusdigital.erp.agentes.llm.ModeloMedido;
import br.com.cactusdigital.erp.agentes.llm.ModeloRouter;
import br.com.cactusdigital.erp.agentes.qualidade.Achado;
import br.com.cactusdigital.erp.agentes.qualidade.Achado.Pendencia;
import br.com.cactusdigital.erp.agentes.qualidade.AgenteQualidadeCadastro;
import br.com.cactusdigital.erp.agentes.qualidade.AvaliadorQualidade;
import br.com.cactusdigital.erp.agentes.qualidade.CadastroQualidadePorta;
import br.com.cactusdigital.erp.agentes.qualidade.DetectorDuplicados;
import br.com.cactusdigital.erp.agentes.qualidade.ProblemaQualidade;
import br.com.cactusdigital.erp.agentes.qualidade.ProblemaQualidade.Origem;
import br.com.cactusdigital.erp.agentes.qualidade.Referencias;
import br.com.cactusdigital.erp.agentes.qualidade.SugestaoModelo;
import br.com.cactusdigital.erp.agentes.repository.AgenteExecucaoRepository;
import br.com.cactusdigital.erp.agentes.repository.QualidadeSugestaoRepository;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Agente de qualidade de cadastro. As regras ({@link AvaliadorQualidade}, {@link DetectorDuplicados}) detectam e
 * sugerem; o modelo só entra onde a regra não resolve (categoria, marca, descrição ilegível), dentro do teto de
 * chamadas/tokens da rodada e do limite mensal da empresa. As sugestões ficam em tabela própria; aceitar corrige o
 * produto no cadastro com o token de quem aceitou (e o PDV recebe pelo cursor de sincronização). Nada muda sozinho e
 * duplicados nunca são mesclados: só sinalizados.
 */
@Service
@RequiredArgsConstructor
public class QualidadeCadastroService {

    private static final Logger log = LoggerFactory.getLogger(QualidadeCadastroService.class);
    private static final int TAMANHO_PAGINA = 200;

    private final ExecucaoService execucao;
    private final ConfiguracaoAgentesService configuracao;
    private final ConsumoService consumo;
    private final ModeloRouter roteador;
    private final SugestaoModelo sugestaoModelo;
    private final CadastroBaseClient cadastro;
    private final CadastroQualidadePorta cadastroQualidade;
    private final QualidadeCadastroProperties propriedades;
    private final QualidadeSugestaoRepository sugestoes;
    private final AgenteExecucaoRepository execucoes;
    private final TransactionTemplate transacao;

    /** Varre os produtos ativos, aplica as regras e recalcula as sugestões abertas da empresa. */
    public QualidadeRodadaResponse gerar(Long empresaId) {
        AgenteExecucao rodada = execucao.preparar(empresaId, AgenteQualidadeCadastro.CODIGO, OrigemExecucao.MANUAL);
        ModeloMedido modelo = abrirModelo(rodada);
        try {
            Referencias refs = referencias();
            List<ProdutoQualidade> produtos = new ArrayList<>();
            List<Achado> achados = new ArrayList<>();
            for (int pagina = 0; produtos.size() < propriedades.maxProdutos(); pagina++) {
                var lote = cadastro.produtosParaQualidade(pagina, TAMANHO_PAGINA);
                if (lote == null || lote.conteudo() == null) {
                    break;
                }
                for (ProdutoQualidade p : lote.conteudo()) {
                    produtos.add(p);
                    achados.addAll(AvaliadorQualidade.avaliar(p, refs));
                }
                if (lote.ultimaPagina() || lote.conteudo().isEmpty()) {
                    break;
                }
            }
            achados.addAll(DetectorDuplicados.detectar(produtos, propriedades.maxRelacionados()));

            List<QualidadeSugestao> rejeitadasAntes = sugestoes.findByEmpresaIdAndSituacao(empresaId, SituacaoSugestao.REJEITADA);
            Set<String> rejeitadasExatas = rejeitadasAntes.stream().map(s -> chave(s.getProdutoId(), s.getTipo(), conteudo(s.getValorSugerido(), s.getRelacionados())))
                    .collect(Collectors.toSet());
            Set<String> rejeitadasPorTipo = rejeitadasAntes.stream().map(s -> s.getProdutoId() + ":" + s.getTipo()).collect(Collectors.toSet());
            List<Achado> candidatos = achados.stream()
                    .filter(a -> a.valorSugerido() != null || a.relacionados() != null
                            ? !rejeitadasExatas.contains(chave(a.produtoId(), a.tipo(), conteudo(a.valorSugerido(), a.relacionados())))
                            : !rejeitadasPorTipo.contains(a.produtoId() + ":" + a.tipo()))
                    .sorted(Comparator.comparingInt((Achado a) -> prioridade(a.tipo())).thenComparing(Achado::produtoId))
                    .limit(propriedades.maxSugestoes()).toList();

            int[] resolvidasPeloModelo = {0};
            List<Achado> finais = resolver(candidatos, refs, modelo, empresaId, resolvidasPeloModelo);
            List<QualidadeSugestao> salvas = transacao.execute(status -> {
                sugestoes.apagarPorSituacao(empresaId, SituacaoSugestao.PROPOSTA);
                return sugestoes.saveAll(finais.stream().map(a -> entidade(empresaId, rodada.getId(), a)).toList());
            });
            fechar(rodada, modelo, SituacaoExecucao.CONCLUIDA, produtos.size(), salvas.size(),
                    salvas.size() + " sugestão(ões) de qualidade em " + produtos.size() + " produto(s) analisado(s).", null);
            return new QualidadeRodadaResponse(rodada.getId(), produtos.size(), salvas.size(), resolvidasPeloModelo[0],
                    modelo != null ? modelo.tokensEntrada() : 0, modelo != null ? modelo.tokensSaida() : 0,
                    salvas.stream().map(QualidadeSugestaoResponse::de).toList());
        } catch (RuntimeException e) {
            log.warn("Agente de qualidade de cadastro falhou (empresa {})", empresaId, e);
            fechar(rodada, modelo, SituacaoExecucao.FALHOU, 0, 0, null, e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName());
            throw e;
        }
    }

    public Page<QualidadeSugestaoResponse> listar(Long empresaId, SituacaoSugestao situacao, ProblemaQualidade tipo, Long produtoId, Pageable pageable) {
        return sugestoes.buscar(empresaId, situacao, tipo, produtoId, pageable).map(QualidadeSugestaoResponse::de);
    }

    public QualidadeSugestaoResponse buscar(Long empresaId, Long id) {
        return QualidadeSugestaoResponse.de(daEmpresa(empresaId, id));
    }

    /**
     * Aceitar = corrige o campo no cadastro (token do usuário). Alerta sem correção (duplicado, GTIN sem conserto) não se
     * aceita, só se dispensa. Se o cadastro recusar, a sugestão continua PROPOSTA com o erro.
     */
    public QualidadeSugestaoResponse aceitar(Long empresaId, Long id, String login) {
        QualidadeSugestao s = daEmpresa(empresaId, id);
        exigirProposta(s);
        if (!s.aplicavel()) {
            throw new BusinessException(AgentesErrorCode.QUALIDADE_SEM_CORRECAO);
        }
        try {
            cadastroQualidade.corrigir(s.getProdutoId(), correcao(s));
        } catch (RuntimeException e) {
            log.warn("Cadastro recusou a correção da sugestão {}", id, e);
            s.setErroAplicacao(truncar("Falha ao corrigir o produto no cadastro: " + e.getMessage(), 500));
            sugestoes.save(s);
            throw new BusinessException(AgentesErrorCode.FALHA_APLICAR, "O cadastro não corrigiu o produto: " + e.getMessage());
        }
        s.setSituacao(SituacaoSugestao.ACEITA);
        s.setErroAplicacao(null);
        s.setDecididoPor(login);
        s.setDecididoEm(Instant.now());
        return QualidadeSugestaoResponse.de(sugestoes.save(s));
    }

    public QualidadeSugestaoResponse rejeitar(Long empresaId, Long id, String login, String motivo) {
        QualidadeSugestao s = daEmpresa(empresaId, id);
        exigirProposta(s);
        s.setSituacao(SituacaoSugestao.REJEITADA);
        s.setDecididoPor(login);
        s.setDecididoEm(Instant.now());
        s.setMotivo(truncar(motivo, 500));
        return QualidadeSugestaoResponse.de(sugestoes.save(s));
    }

    // ---- apoio -----------------------------------------------------------------------------------------------------

    static CadastroQualidadePorta.Correcao correcao(QualidadeSugestao s) {
        return switch (s.getCampo()) {
            case NCM -> new CadastroQualidadePorta.Correcao(s.getIdSugerido(), null, null, null, null, null);
            case GTIN -> new CadastroQualidadePorta.Correcao(null, s.getValorSugerido(), null, null, null, null);
            case NOME -> new CadastroQualidadePorta.Correcao(null, null, s.getValorSugerido(), null, null, null);
            case UNIDADE -> new CadastroQualidadePorta.Correcao(null, null, null, s.getIdSugerido(), null, null);
            case MARCA -> new CadastroQualidadePorta.Correcao(null, null, null, null, s.getIdSugerido(), null);
            case SUBGRUPO -> new CadastroQualidadePorta.Correcao(null, null, null, null, null, s.getIdSugerido());
        };
    }

    /** NCM sem tabela e categoria/marca/descrição sem regra são resolvidos aqui; o que não resolver cai fora ou vira só alerta. */
    private List<Achado> resolver(List<Achado> candidatos, Referencias refs, ModeloMedido modelo, Long empresaId, int[] resolvidasPeloModelo) {
        Orcamento orcamento = new Orcamento(modelo, empresaId);
        Map<String, Optional<ReferenciaCadastro>> ncms = new HashMap<>();
        List<ReferenciaCadastro> marcas = opcoes(refs.marcas());
        List<ReferenciaCadastro> subgrupos = opcoes(refs.subgrupos());
        List<Achado> saida = new ArrayList<>();
        for (Achado a : candidatos) {
            switch (a.pendencia()) {
                case NENHUMA -> saida.add(a);
                case NCM_NA_TABELA -> saida.add(resolverNcm(a, ncms));
                case CATEGORIA -> escolher(a, "categoria", subgrupos, orcamento, modelo).ifPresent(r -> {
                    resolvidasPeloModelo[0]++;
                    saida.add(a.comSugestao(r.nome(), r.id(), Origem.MODELO, "O modelo escolheu a categoria \"" + r.nome() + "\" pela descrição; confira antes de aceitar."));
                });
                case MARCA -> escolher(a, "marca", marcas, orcamento, modelo).ifPresent(r -> {
                    resolvidasPeloModelo[0]++;
                    saida.add(a.comSugestao(r.nome(), r.id(), Origem.MODELO, "O modelo escolheu a marca \"" + r.nome() + "\" pela descrição; confira antes de aceitar."));
                });
                case DESCRICAO -> {
                    Optional<String> limpa = orcamento.permite() ? orcamento.contar(() -> sugestaoModelo.limparDescricao(modelo, a.valorAtual())) : Optional.empty();
                    if (limpa.isPresent()) {
                        resolvidasPeloModelo[0]++;
                        saida.add(a.comSugestao(limpa.get(), null, Origem.MODELO, "A regra não deixou a descrição legível; o modelo reescreveu mantendo os números. Confira antes de aceitar."));
                    } else if (a.valorSugerido() != null) {
                        saida.add(a.comSugestao(a.valorSugerido(), null, Origem.REGRA, a.justificativa()));
                    }
                }
            }
        }
        return saida;
    }

    private Achado resolverNcm(Achado a, Map<String, Optional<ReferenciaCadastro>> cache) {
        Optional<ReferenciaCadastro> ncm = cache.computeIfAbsent(a.valorSugerido(), codigo -> {
            try {
                return cadastro.ncmPorCodigo(codigo);
            } catch (RuntimeException e) {
                log.info("Não foi possível consultar o NCM {} no cadastro: {}", codigo, e.getMessage());
                return Optional.empty();
            }
        });
        if (ncm.isPresent()) {
            return a.comSugestao(ncm.get().codigo(), ncm.get().id(), Origem.REGRA, a.justificativa());
        }
        return new Achado(a.produtoId(), a.produtoNome(), a.tipo(), a.campo(), a.valorAtual(), null, null, Origem.REGRA, null,
                "NCM \"" + a.valorAtual() + "\" inválido e o código " + a.valorSugerido() + " não consta na tabela de NCM: informe o código correto.",
                Pendencia.NENHUMA);
    }

    private Optional<ReferenciaCadastro> escolher(Achado a, String tipo, List<ReferenciaCadastro> opcoes, Orcamento orcamento, ModeloMedido modelo) {
        if (!orcamento.permite() || opcoes.isEmpty()) {
            return Optional.empty();
        }
        return orcamento.contar(() -> sugestaoModelo.escolher(modelo, tipo, a.produtoNome(), opcoes));
    }

    private List<ReferenciaCadastro> opcoes(List<ReferenciaCadastro> todas) {
        return todas.stream().filter(r -> !Referencias.placeholder(r.nome())).limit(propriedades.maxOpcoesModelo()).toList();
    }

    /** Se as tabelas de apoio não carregarem, a rodada segue só com as regras que não dependem delas. */
    private Referencias referencias() {
        try {
            return new Referencias(cadastro.unidades(), cadastro.marcas(), cadastro.subgrupos());
        } catch (RuntimeException e) {
            log.warn("Tabelas de apoio do cadastro indisponíveis; o agente de qualidade segue sem elas: {}", e.getMessage());
            return Referencias.vazias();
        }
    }

    /** Contador de custo do modelo na rodada: teto de chamadas, de tokens da rodada e limite mensal da empresa. */
    private final class Orcamento {
        private final ModeloMedido modelo;
        private final AgenteEmpresa empresa;
        private final long consumidoNoMes;
        private int chamadas;

        Orcamento(ModeloMedido modelo, Long empresaId) {
            this.modelo = modelo;
            this.empresa = modelo != null ? configuracao.empresa(empresaId) : null;
            this.consumidoNoMes = modelo != null ? consumo.tokensNoMes(empresaId) : 0;
        }

        boolean permite() {
            if (modelo == null) {
                return false;
            }
            long gasto = modelo.tokensEntrada() + modelo.tokensSaida();
            return chamadas < propriedades.maxChamadasModelo() && gasto < propriedades.maxTokensRodada()
                    && (empresa.getLimiteMensalTokens() == null || consumidoNoMes + gasto < empresa.getLimiteMensalTokens());
        }

        <T> T contar(java.util.function.Supplier<T> chamada) {
            chamadas++;
            return chamada.get();
        }
    }

    /** Sem modelo disponível (Ollama fora do ar, sem chave de nuvem) a rodada segue só com as regras. */
    private ModeloMedido abrirModelo(AgenteExecucao rodada) {
        if (propriedades.maxChamadasModelo() <= 0) {
            return null;
        }
        try {
            return new ModeloMedido(roteador.para(rodada.getEmpresaId(), rodada.getPerfilModelo()));
        } catch (RuntimeException e) {
            log.info("Agente de qualidade segue sem modelo: {}", e.getMessage());
            return null;
        }
    }

    private void fechar(AgenteExecucao rodada, ModeloMedido modelo, SituacaoExecucao situacao, int itens, int propostas, String resumo, String erro) {
        rodada.setSituacao(situacao);
        rodada.setItensAnalisados(itens);
        rodada.setPropostasGeradas(propostas);
        rodada.setResumo(truncar(resumo, 500));
        rodada.setErro(truncar(erro, 500));
        if (modelo != null) {
            rodada.setTokensEntrada(modelo.tokensEntrada());
            rodada.setTokensSaida(modelo.tokensSaida());
        }
        rodada.setFim(Instant.now());
        execucoes.save(rodada);
    }

    private static int prioridade(ProblemaQualidade tipo) {
        return switch (tipo) {
            case NCM_INVALIDO -> 0;
            case GTIN_INVALIDO -> 1;
            case DUPLICADO_PROVAVEL -> 2;
            case UNIDADE_INCOERENTE -> 3;
            case SEM_CATEGORIA -> 4;
            case SEM_MARCA -> 5;
            case DESCRICAO_FORA_PADRAO -> 6;
        };
    }

    private static String chave(Long produtoId, ProblemaQualidade tipo, String conteudo) {
        return produtoId + ":" + tipo + ":" + conteudo;
    }

    private static String conteudo(String valorSugerido, String relacionados) {
        return valorSugerido != null ? valorSugerido : relacionados != null ? relacionados : "";
    }

    private static QualidadeSugestao entidade(Long empresaId, Long execucaoId, Achado a) {
        return QualidadeSugestao.builder().empresaId(empresaId).execucaoId(execucaoId).produtoId(a.produtoId())
                .produtoNome(truncar(a.produtoNome() != null ? a.produtoNome() : "Produto " + a.produtoId(), 255)).tipo(a.tipo())
                .campo(a.campo()).valorAtual(truncar(a.valorAtual(), 255)).valorSugerido(truncar(a.valorSugerido(), 255))
                .idSugerido(a.idSugerido()).origem(a.origem()).relacionados(truncar(a.relacionados(), 255))
                .justificativa(truncar(a.justificativa(), 600)).situacao(SituacaoSugestao.PROPOSTA).build();
    }

    private QualidadeSugestao daEmpresa(Long empresaId, Long id) {
        return sugestoes.findByIdAndEmpresaId(id, empresaId)
                .orElseThrow(() -> new BusinessException(AgentesErrorCode.QUALIDADE_SUGESTAO_NAO_ENCONTRADA));
    }

    private static void exigirProposta(QualidadeSugestao s) {
        if (s.getSituacao() != SituacaoSugestao.PROPOSTA) {
            throw new BusinessException(AgentesErrorCode.SUGESTAO_SITUACAO_INVALIDA);
        }
    }

    private static String truncar(String texto, int max) {
        return texto == null || texto.length() <= max ? texto : texto.substring(0, max - 1) + "…";
    }
}
