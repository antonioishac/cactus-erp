package br.com.cactusdigital.erp.agentes.service;

import br.com.cactusdigital.erp.agentes.cliente.CadastroBaseClient;
import br.com.cactusdigital.erp.agentes.cliente.ProdutoPreco;
import br.com.cactusdigital.erp.agentes.config.PrecoMargemProperties;
import br.com.cactusdigital.erp.agentes.dto.PrecoRodadaResponse;
import br.com.cactusdigital.erp.agentes.dto.PrecoSugestaoResponse;
import br.com.cactusdigital.erp.agentes.entity.AgenteEmpresa;
import br.com.cactusdigital.erp.agentes.entity.AgenteExecucao;
import br.com.cactusdigital.erp.agentes.entity.OrigemExecucao;
import br.com.cactusdigital.erp.agentes.entity.PrecoSugestao;
import br.com.cactusdigital.erp.agentes.entity.SituacaoExecucao;
import br.com.cactusdigital.erp.agentes.entity.SituacaoSugestao;
import br.com.cactusdigital.erp.agentes.exception.AgentesErrorCode;
import br.com.cactusdigital.erp.agentes.llm.ModeloMedido;
import br.com.cactusdigital.erp.agentes.llm.ModeloRouter;
import br.com.cactusdigital.erp.agentes.preco.AgentePrecoMargem;
import br.com.cactusdigital.erp.agentes.preco.CadastroPrecoPorta;
import br.com.cactusdigital.erp.agentes.preco.ComentarioPrecoModelo;
import br.com.cactusdigital.erp.agentes.preco.ProducaoPrecoPorta;
import br.com.cactusdigital.erp.agentes.preco.PrecificadorMargem;
import br.com.cactusdigital.erp.agentes.preco.PrecificadorMargem.Motivo;
import br.com.cactusdigital.erp.agentes.preco.PrecificadorMargem.Parado;
import br.com.cactusdigital.erp.agentes.preco.PrecificadorMargem.Sugestao;
import br.com.cactusdigital.erp.agentes.reposicao.EstoqueClient;
import br.com.cactusdigital.erp.agentes.repository.AgenteExecucaoRepository;
import br.com.cactusdigital.erp.agentes.repository.PrecoSugestaoRepository;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.rest.PageResponse;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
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
 * Agente de preço e margem. As regras ({@link PrecificadorMargem}) decidem; o modelo só escreve uma frase de contexto
 * ({@link ComentarioPrecoModelo}), dentro do teto de chamadas/tokens da rodada e do limite mensal da empresa. As
 * sugestões ficam em tabela própria; aceitar altera o preço no cadastro com o token de quem aceitou (e o PDV recebe pelo
 * cursor de sincronização). Nada muda de preço sozinho.
 */
@Service
@RequiredArgsConstructor
public class PrecoMargemService {

    private static final Logger log = LoggerFactory.getLogger(PrecoMargemService.class);
    private static final int TAMANHO_PAGINA = 200;

    private final ExecucaoService execucao;
    private final ConfiguracaoAgentesService configuracao;
    private final ConsumoService consumo;
    private final ModeloRouter roteador;
    private final ComentarioPrecoModelo comentario;
    private final CadastroBaseClient cadastro;
    private final EstoqueClient estoque;
    private final CadastroPrecoPorta cadastroPreco;
    private final ProducaoPrecoPorta producao;
    private final PrecoMargemProperties propriedades;
    private final PrecoSugestaoRepository sugestoes;
    private final AgenteExecucaoRepository execucoes;
    private final TransactionTemplate transacao;

    /** Varre os produtos ativos, aplica as regras e recalcula as sugestões abertas da empresa. */
    public PrecoRodadaResponse gerar(Long empresaId) {
        AgenteExecucao rodada = execucao.preparar(empresaId, AgentePrecoMargem.CODIGO, OrigemExecucao.MANUAL);
        ModeloMedido modelo = abrirModelo(rodada);
        try {
            Map<Long, Parado> parados = parados(empresaId);
            int analisados = 0;
            int semBase = 0;
            List<Sugestao> achadas = new ArrayList<>();
            for (int pagina = 0; analisados < propriedades.maxProdutos(); pagina++) {
                PageResponse<ProdutoPreco> lote = cadastro.produtosAtivos(pagina, TAMANHO_PAGINA);
                if (lote == null || lote.conteudo() == null) {
                    break;
                }
                for (ProdutoPreco p : lote.conteudo()) {
                    analisados++;
                    var produto = new PrecificadorMargem.Produto(p.id(), p.nome(), p.valorCusto(), p.valorCompra(), p.valorVenda());
                    if (PrecificadorMargem.custoEfetivo(produto) == null || p.valorVenda() == null || p.valorVenda().signum() <= 0) {
                        semBase++;
                        continue;
                    }
                    PrecificadorMargem.avaliar(produto, parados.get(p.id()), propriedades).ifPresent(achadas::add);
                }
                if (lote.ultimaPagina() || lote.conteudo().isEmpty()) {
                    break;
                }
            }
            List<Sugestao> ordenadas = achadas.stream().sorted(Comparator.comparing(PrecoMargemService::prioridade)
                    .thenComparing(Sugestao::margemAtual)).limit(propriedades.maxSugestoes()).toList();

            Set<String> rejeitadas = sugestoes.findByEmpresaIdAndSituacao(empresaId, SituacaoSugestao.REJEITADA).stream()
                    .map(s -> chave(s.getProdutoId(), s.getPrecoSugerido())).collect(Collectors.toSet());
            // Produto com sugestão aberta pela ficha técnica fica com ela: o custo da ficha é mais fiel que o do cadastro.
            Set<Long> daFicha = sugestoes.findByEmpresaIdAndSituacao(empresaId, SituacaoSugestao.PROPOSTA).stream()
                    .filter(s -> s.getTipo() == Motivo.MARGEM_FICHA).map(PrecoSugestao::getProdutoId).collect(Collectors.toSet());
            List<Sugestao> novas = ordenadas.stream().filter(s -> !daFicha.contains(s.produtoId())
                    && !rejeitadas.contains(chave(s.produtoId(), s.precoSugerido()))).toList();

            Map<Long, String> comentarios = comentar(novas, modelo, empresaId);
            List<PrecoSugestao> salvas = transacao.execute(status -> {
                sugestoes.apagarForaDoTipo(empresaId, SituacaoSugestao.PROPOSTA, Motivo.MARGEM_FICHA);
                return sugestoes.saveAll(novas.stream().map(s -> entidade(empresaId, rodada.getId(), s, comentarios.get(s.produtoId()))).toList());
            });
            fechar(rodada, modelo, SituacaoExecucao.CONCLUIDA, analisados, salvas.size(),
                    salvas.size() + " sugestão(ões) de preço em " + analisados + " produto(s) analisado(s).", null);
            return new PrecoRodadaResponse(rodada.getId(), analisados, semBase, salvas.size(), comentarios.size(),
                    modelo != null ? modelo.tokensEntrada() : 0, modelo != null ? modelo.tokensSaida() : 0,
                    salvas.stream().map(PrecoSugestaoResponse::de).toList());
        } catch (RuntimeException e) {
            log.warn("Agente de preço falhou (empresa {})", empresaId, e);
            fechar(rodada, modelo, SituacaoExecucao.FALHOU, 0, 0, null, e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName());
            throw e;
        }
    }

    /**
     * Sugestões a partir das fichas técnicas (PRD-21): o preço é o que o producao-service calculou pelo perfil; o modelo só
     * comenta. Substitui as abertas por ficha e as abertas dos mesmos produtos.
     */
    public PrecoRodadaResponse gerarPorFicha(Long empresaId, Long perfilId) {
        AgenteExecucao rodada = execucao.preparar(empresaId, AgentePrecoMargem.CODIGO, OrigemExecucao.MANUAL);
        ModeloMedido modelo = abrirModelo(rodada);
        try {
            ProducaoPrecoPorta.Alertas alertas = producao.alertas(perfilId);
            Set<String> rejeitadas = sugestoes.findByEmpresaIdAndSituacao(empresaId, SituacaoSugestao.REJEITADA).stream()
                    .map(s -> chave(s.getProdutoId(), s.getPrecoSugerido())).collect(Collectors.toSet());
            Set<Long> vistos = new HashSet<>();
            List<Sugestao> novas = alertas.itens().stream()
                    .filter(i -> i.precoAtual() != null && i.precoAtual().signum() > 0 && i.precoSugerido() != null
                            && i.precoSugerido().compareTo(i.precoAtual()) > 0 && i.custoUnitario() != null)
                    .filter(i -> !rejeitadas.contains(chave(i.produtoId(), i.precoSugerido())) && vistos.add(i.produtoId()))
                    .limit(propriedades.maxSugestoes())
                    .map(PrecoMargemService::daFicha).toList();

            Map<Long, String> comentarios = comentar(novas, modelo, empresaId);
            List<PrecoSugestao> salvas = transacao.execute(status -> {
                sugestoes.apagarPorTipo(empresaId, SituacaoSugestao.PROPOSTA, Motivo.MARGEM_FICHA);
                if (!vistos.isEmpty()) {
                    sugestoes.apagarDosProdutos(empresaId, SituacaoSugestao.PROPOSTA, vistos);
                }
                return sugestoes.saveAll(novas.stream().map(s -> entidade(empresaId, rodada.getId(), s, comentarios.get(s.produtoId()))).toList());
            });
            int analisados = alertas.avaliadas() + alertas.naoAvaliadas();
            fechar(rodada, modelo, SituacaoExecucao.CONCLUIDA, analisados, salvas.size(),
                    salvas.size() + " sugestão(ões) de preço em " + analisados + " ficha(s) técnica(s)."
                            + (alertas.truncado() ? " Limite de fichas atingido: há fichas não avaliadas." : ""), null);
            return new PrecoRodadaResponse(rodada.getId(), analisados, alertas.naoAvaliadas(), salvas.size(), comentarios.size(),
                    modelo != null ? modelo.tokensEntrada() : 0, modelo != null ? modelo.tokensSaida() : 0,
                    salvas.stream().map(PrecoSugestaoResponse::de).toList());
        } catch (RuntimeException e) {
            log.warn("Agente de preço (fichas) falhou (empresa {})", empresaId, e);
            fechar(rodada, modelo, SituacaoExecucao.FALHOU, 0, 0, null, e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName());
            throw e;
        }
    }

    private static Sugestao daFicha(ProducaoPrecoPorta.Item i) {
        BigDecimal margemAtual = PrecificadorMargem.margem(i.precoAtual(), i.custoUnitario());
        BigDecimal margemNova = PrecificadorMargem.margem(i.precoSugerido(), i.custoUnitario());
        String justificativa = "Pela ficha técnica, o lucro ao preço atual é %s%%, abaixo do alvo de %s%% do perfil de preço. O preço calculado pelo perfil é R$ %s."
                .formatted(br(i.margemAtualPercentual()), br(i.lucroAlvoPercentual()), br(i.precoSugerido()));
        return new Sugestao(i.produtoId(), i.descricao(), Motivo.MARGEM_FICHA, i.custoUnitario(), i.precoAtual(), i.precoSugerido(),
                margemAtual, margemNova, null, justificativa);
    }

    private static String br(BigDecimal v) {
        return v.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString().replace('.', ',');
    }

    public Page<PrecoSugestaoResponse> listar(Long empresaId, SituacaoSugestao situacao, Motivo tipo, Long produtoId, Pageable pageable) {
        return sugestoes.buscar(empresaId, situacao, tipo, produtoId, pageable).map(PrecoSugestaoResponse::de);
    }

    public PrecoSugestaoResponse buscar(Long empresaId, Long id) {
        return PrecoSugestaoResponse.de(daEmpresa(empresaId, id));
    }

    /** Aceitar = troca o preço no cadastro (token do usuário). Se o cadastro recusar, a sugestão continua PROPOSTA com o erro. */
    public PrecoSugestaoResponse aceitar(Long empresaId, Long id, String login) {
        PrecoSugestao s = daEmpresa(empresaId, id);
        exigirProposta(s);
        try {
            cadastroPreco.atualizarPrecoVenda(s.getProdutoId(), s.getPrecoSugerido());
        } catch (RuntimeException e) {
            log.warn("Cadastro recusou o novo preço da sugestão {}", id, e);
            s.setErroAplicacao(truncar("Falha ao alterar o preço no cadastro: " + e.getMessage(), 500));
            sugestoes.save(s);
            throw new BusinessException(AgentesErrorCode.FALHA_APLICAR, "O cadastro não alterou o preço: " + e.getMessage());
        }
        s.setSituacao(SituacaoSugestao.ACEITA);
        s.setErroAplicacao(null);
        s.setDecididoPor(login);
        s.setDecididoEm(Instant.now());
        return PrecoSugestaoResponse.de(sugestoes.save(s));
    }

    public PrecoSugestaoResponse rejeitar(Long empresaId, Long id, String login, String motivo) {
        PrecoSugestao s = daEmpresa(empresaId, id);
        exigirProposta(s);
        s.setSituacao(SituacaoSugestao.REJEITADA);
        s.setDecididoPor(login);
        s.setDecididoEm(Instant.now());
        s.setMotivo(truncar(motivo, 500));
        return PrecoSugestaoResponse.de(sugestoes.save(s));
    }

    // ---- apoio -----------------------------------------------------------------------------------------------------

    /** Reajuste por margem/custo antes de promoção; dentro de cada um, a pior margem primeiro. */
    private static int prioridade(Sugestao s) {
        return s.motivo() == Motivo.ESTOQUE_PARADO ? 1 : 0;
    }

    private static String chave(Long produtoId, BigDecimal preco) {
        return produtoId + ":" + preco.stripTrailingZeros().toPlainString();
    }

    /** Sem estoque parado (serviço fora do ar) o agente ainda sugere reajustes de margem; só não sugere promoção. */
    private Map<Long, Parado> parados(Long empresaId) {
        try {
            List<EstoqueClient.Parado> lista = estoque.parados(empresaId, propriedades.diasEstoqueParado(), 500);
            Map<Long, Parado> mapa = new HashMap<>();
            if (lista != null) {
                lista.forEach(p -> mapa.put(p.produtoId(), new Parado(p.quantidade(), p.valorImobilizado())));
            }
            return mapa;
        } catch (RuntimeException e) {
            log.warn("Estoque parado indisponível; o agente de preço segue sem promoções: {}", e.getMessage());
            return Map.of();
        }
    }

    /** O modelo comenta só as primeiras sugestões, até o teto de chamadas e de tokens da rodada e do mês. */
    private Map<Long, String> comentar(List<Sugestao> lista, ModeloMedido modelo, Long empresaId) {
        Map<Long, String> saida = new HashMap<>();
        if (modelo == null) {
            return saida;
        }
        AgenteEmpresa empresa = configuracao.empresa(empresaId);
        long consumidoNoMes = consumo.tokensNoMes(empresaId);
        int chamadas = 0;
        for (Sugestao s : lista) {
            long gasto = modelo.tokensEntrada() + modelo.tokensSaida();
            if (chamadas >= propriedades.maxChamadasModelo() || gasto >= propriedades.maxTokensRodada()
                    || (empresa.getLimiteMensalTokens() != null && consumidoNoMes + gasto >= empresa.getLimiteMensalTokens())) {
                break;
            }
            chamadas++;
            comentario.comentar(modelo, s).ifPresent(c -> saida.put(s.produtoId(), c));
        }
        return saida;
    }

    /** Sem modelo disponível (Ollama fora do ar, sem chave de nuvem) a rodada segue só com as regras. */
    private ModeloMedido abrirModelo(AgenteExecucao rodada) {
        if (propriedades.maxChamadasModelo() <= 0) {
            return null;
        }
        try {
            return new ModeloMedido(roteador.para(rodada.getEmpresaId(), rodada.getPerfilModelo()));
        } catch (RuntimeException e) {
            log.info("Agente de preço segue sem modelo: {}", e.getMessage());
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

    private static PrecoSugestao entidade(Long empresaId, Long execucaoId, Sugestao s, String comentarioModelo) {
        return PrecoSugestao.builder().empresaId(empresaId).execucaoId(execucaoId).produtoId(s.produtoId())
                .produtoNome(truncar(s.produtoNome() != null ? s.produtoNome() : "Produto " + s.produtoId(), 255)).tipo(s.motivo())
                .custoEfetivo(s.custoEfetivo()).precoAtual(s.precoAtual()).precoSugerido(s.precoSugerido())
                .margemAtual(s.margemAtual()).margemSugerida(s.margemSugerida()).quantidadeParada(s.quantidadeParada())
                .justificativa(truncar(s.justificativa(), 600)).comentarioModelo(truncar(comentarioModelo, 300))
                .situacao(SituacaoSugestao.PROPOSTA).build();
    }

    private PrecoSugestao daEmpresa(Long empresaId, Long id) {
        return sugestoes.findByIdAndEmpresaId(id, empresaId)
                .orElseThrow(() -> new BusinessException(AgentesErrorCode.PRECO_SUGESTAO_NAO_ENCONTRADA));
    }

    private static void exigirProposta(PrecoSugestao s) {
        if (s.getSituacao() != SituacaoSugestao.PROPOSTA) {
            throw new BusinessException(AgentesErrorCode.SUGESTAO_SITUACAO_INVALIDA);
        }
    }

    private static String truncar(String texto, int max) {
        return texto == null || texto.length() <= max ? texto : texto.substring(0, max - 1) + "…";
    }
}
