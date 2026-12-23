package br.com.cactusdigital.erp.agentes.service;

import br.com.cactusdigital.erp.agentes.conciliacao.AgenteConciliacao;
import br.com.cactusdigital.erp.agentes.conciliacao.CombinadorExtrato;
import br.com.cactusdigital.erp.agentes.conciliacao.CombinadorExtrato.Candidato;
import br.com.cactusdigital.erp.agentes.conciliacao.DesempateModelo;
import br.com.cactusdigital.erp.agentes.conciliacao.FinanceiroConciliacaoPorta;
import br.com.cactusdigital.erp.agentes.config.ConciliacaoProperties;
import br.com.cactusdigital.erp.agentes.dto.ConciliacaoRodadaResponse;
import br.com.cactusdigital.erp.agentes.dto.ConciliacaoSugestaoResponse;
import br.com.cactusdigital.erp.agentes.entity.AgenteEmpresa;
import br.com.cactusdigital.erp.agentes.entity.AgenteExecucao;
import br.com.cactusdigital.erp.agentes.entity.ConciliacaoSugestao;
import br.com.cactusdigital.erp.agentes.entity.OrigemExecucao;
import br.com.cactusdigital.erp.agentes.entity.SituacaoExecucao;
import br.com.cactusdigital.erp.agentes.entity.SituacaoSugestao;
import br.com.cactusdigital.erp.agentes.exception.AgentesErrorCode;
import br.com.cactusdigital.erp.agentes.llm.ModeloMedido;
import br.com.cactusdigital.erp.agentes.llm.ModeloRouter;
import br.com.cactusdigital.erp.agentes.repository.AgenteExecucaoRepository;
import br.com.cactusdigital.erp.agentes.repository.ConciliacaoSugestaoRepository;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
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
 * Conciliação bancária assistida. Regras determinísticas ({@link CombinadorExtrato}) escolhem os pares; o modelo só
 * desempata dois candidatos empatados e explica ({@link DesempateModelo}), dentro do teto de chamadas/tokens da rodada e
 * do limite mensal da empresa. As sugestões ficam em tabela própria; aceitar chama a conciliação do financeiro com o
 * token de quem aceitou. Nada concilia sozinho.
 */
@Service
@RequiredArgsConstructor
public class ConciliacaoAssistidaService {

    private static final Logger log = LoggerFactory.getLogger(ConciliacaoAssistidaService.class);

    private final ExecucaoService execucao;
    private final ConfiguracaoAgentesService configuracao;
    private final ConsumoService consumo;
    private final ModeloRouter roteador;
    private final DesempateModelo desempate;
    private final FinanceiroConciliacaoPorta financeiro;
    private final ConciliacaoProperties propriedades;
    private final ConciliacaoSugestaoRepository sugestoes;
    private final AgenteExecucaoRepository execucoes;
    private final TransactionTemplate transacao;

    /** Lê as pendências da conta no financeiro, recalcula as sugestões abertas e devolve a rodada. */
    public ConciliacaoRodadaResponse gerar(Long empresaId, Long contaBancariaId) {
        AgenteExecucao rodada = execucao.preparar(empresaId, AgenteConciliacao.CODIGO, OrigemExecucao.MANUAL);
        ModeloMedido modelo = abrirModelo(rodada);
        try {
            FinanceiroConciliacaoPorta.Pendencias pend = financeiro.pendencias(contaBancariaId);
            List<CombinadorExtrato.ItemExtrato> itens = pend.itensExtratoPendentes().stream()
                    .map(i -> new CombinadorExtrato.ItemExtrato(i.id(), i.dataMovimento(), i.historico(), i.valor())).toList();
            List<CombinadorExtrato.Movimento> movimentos = pend.movimentosPendentes().stream()
                    .map(m -> new CombinadorExtrato.Movimento(m.id(), m.credito(), m.dataMovimento(), m.historico(), m.valor())).toList();

            Set<String> rejeitados = sugestoes.findByEmpresaIdAndContaBancariaIdAndSituacao(empresaId, contaBancariaId, SituacaoSugestao.REJEITADA)
                    .stream().map(s -> s.getExtratoItemId() + ":" + s.getMovimentoId()).collect(Collectors.toSet());
            List<Candidato> candidatos = CombinadorExtrato
                    .candidatos(itens, movimentos, propriedades.toleranciaDias(), propriedades.pontuacaoMinima()).stream()
                    .filter(c -> !rejeitados.contains(c.item().id() + ":" + c.movimento().id())).toList();

            AgenteEmpresa empresa = configuracao.empresa(empresaId);
            List<Escolhido> escolhidos = escolher(candidatos, modelo, empresa, empresaId);

            List<ConciliacaoSugestao> salvas = transacao.execute(status -> {
                sugestoes.apagarPorSituacao(empresaId, contaBancariaId, SituacaoSugestao.PROPOSTA);
                return sugestoes.saveAll(escolhidos.stream().map(e -> entidade(empresaId, rodada.getId(), contaBancariaId, e)).toList());
            });
            int desempates = (int) escolhidos.stream().filter(Escolhido::desempateModelo).count();
            fechar(rodada, modelo, SituacaoExecucao.CONCLUIDA, itens.size(), salvas.size(),
                    salvas.size() + " sugestão(ões) para " + itens.size() + " item(ns) do extrato pendente(s).", null);
            return new ConciliacaoRodadaResponse(rodada.getId(), itens.size(), salvas.size(), desempates,
                    modelo != null ? modelo.tokensEntrada() : 0, modelo != null ? modelo.tokensSaida() : 0,
                    salvas.stream().map(ConciliacaoSugestaoResponse::de).toList());
        } catch (RuntimeException e) {
            log.warn("Conciliação assistida falhou (empresa {}, conta {})", empresaId, contaBancariaId, e);
            fechar(rodada, modelo, SituacaoExecucao.FALHOU, 0, 0, null, e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName());
            throw e;
        }
    }

    public Page<ConciliacaoSugestaoResponse> listar(Long empresaId, Long contaBancariaId, SituacaoSugestao situacao, Pageable pageable) {
        return sugestoes.buscar(empresaId, contaBancariaId, situacao, pageable).map(ConciliacaoSugestaoResponse::de);
    }

    public ConciliacaoSugestaoResponse buscar(Long empresaId, Long id) {
        return ConciliacaoSugestaoResponse.de(daEmpresa(empresaId, id));
    }

    /** Aceitar = concilia no financeiro (token do usuário). Se o financeiro recusar, a sugestão continua PROPOSTA com o erro. */
    public ConciliacaoSugestaoResponse aceitar(Long empresaId, Long id, String login) {
        ConciliacaoSugestao s = daEmpresa(empresaId, id);
        exigirProposta(s);
        try {
            financeiro.conciliar(s.getExtratoItemId(), s.getMovimentoId());
        } catch (RuntimeException e) {
            log.warn("Financeiro recusou a conciliação da sugestão {}", id, e);
            s.setErroAplicacao(truncar("Falha ao conciliar no financeiro: " + e.getMessage(), 500));
            sugestoes.save(s);
            throw new BusinessException(AgentesErrorCode.FALHA_APLICAR, "O financeiro não conciliou este par: " + e.getMessage());
        }
        s.setSituacao(SituacaoSugestao.ACEITA);
        s.setErroAplicacao(null);
        s.setDecididoPor(login);
        s.setDecididoEm(Instant.now());
        return ConciliacaoSugestaoResponse.de(sugestoes.save(s));
    }

    public ConciliacaoSugestaoResponse rejeitar(Long empresaId, Long id, String login, String motivo) {
        ConciliacaoSugestao s = daEmpresa(empresaId, id);
        exigirProposta(s);
        s.setSituacao(SituacaoSugestao.REJEITADA);
        s.setDecididoPor(login);
        s.setDecididoEm(Instant.now());
        s.setMotivo(truncar(motivo, 500));
        return ConciliacaoSugestaoResponse.de(sugestoes.save(s));
    }

    // ---- seleção ---------------------------------------------------------------------------------------------------

    private record Escolhido(Candidato candidato, String justificativa, boolean desempateModelo) {
    }

    /** Guloso por pontuação (cada extrato e cada lançamento no máximo uma vez); empate de 2 opções vai ao modelo, se houver orçamento. */
    private List<Escolhido> escolher(List<Candidato> candidatos, ModeloMedido modelo, AgenteEmpresa empresa, Long empresaId) {
        Map<Long, List<Candidato>> porItem = candidatos.stream().collect(Collectors.groupingBy(c -> c.item().id()));
        Set<Long> itensUsados = new HashSet<>();
        Set<Long> movimentosUsados = new HashSet<>();
        List<Escolhido> saida = new ArrayList<>();
        int chamadas = 0;
        long consumidoNoMes = modelo != null ? consumo.tokensNoMes(empresaId) : 0;
        for (Candidato c : candidatos) {
            if (itensUsados.contains(c.item().id()) || movimentosUsados.contains(c.movimento().id())) {
                continue;
            }
            Optional<Candidato> empatado = porItem.get(c.item().id()).stream()
                    .filter(o -> !o.movimento().id().equals(c.movimento().id()) && !movimentosUsados.contains(o.movimento().id())
                            && c.pontuacao().subtract(o.pontuacao()).compareTo(propriedades.margemEmpate()) <= 0)
                    .findFirst();
            Candidato escolhido = c;
            String justificativa = c.justificativa();
            boolean usouModelo = false;
            if (empatado.isPresent()) {
                if (modelo != null && chamadas < propriedades.maxChamadasModelo()
                        && modelo.tokensEntrada() + modelo.tokensSaida() < propriedades.maxTokensRodada()
                        && !limiteMensalAtingido(empresa, consumidoNoMes, modelo)) {
                    chamadas++;
                    Optional<DesempateModelo.Escolha> decisao = desempate.decidir(modelo, c, empatado.get());
                    if (decisao.isPresent()) {
                        usouModelo = true;
                        if (decisao.get().alternativa()) {
                            escolhido = empatado.get();
                        }
                        justificativa = escolhido.justificativa() + " Havia outra opção quase igual; desempate do modelo: "
                                + (decisao.get().justificativa().isBlank() ? "preferiu esta." : decisao.get().justificativa());
                    } else {
                        justificativa += " Há outra opção quase igual; confira antes de aceitar.";
                    }
                } else {
                    justificativa += " Há outra opção quase igual; confira antes de aceitar.";
                }
            }
            itensUsados.add(escolhido.item().id());
            movimentosUsados.add(escolhido.movimento().id());
            saida.add(new Escolhido(escolhido, truncar(justificativa, 500), usouModelo));
        }
        return saida;
    }

    private static boolean limiteMensalAtingido(AgenteEmpresa empresa, long consumidoNoMes, ModeloMedido modelo) {
        return empresa.getLimiteMensalTokens() != null
                && consumidoNoMes + modelo.tokensEntrada() + modelo.tokensSaida() >= empresa.getLimiteMensalTokens();
    }

    /** Sem modelo disponível (Ollama fora do ar, sem chave de nuvem) a rodada segue só com as regras. */
    private ModeloMedido abrirModelo(AgenteExecucao rodada) {
        if (propriedades.maxChamadasModelo() <= 0) {
            return null;
        }
        try {
            return new ModeloMedido(roteador.para(rodada.getEmpresaId(), rodada.getPerfilModelo()));
        } catch (RuntimeException e) {
            log.info("Conciliação assistida segue sem modelo: {}", e.getMessage());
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

    private static ConciliacaoSugestao entidade(Long empresaId, Long execucaoId, Long contaId, Escolhido e) {
        Candidato c = e.candidato();
        return ConciliacaoSugestao.builder().empresaId(empresaId).execucaoId(execucaoId).contaBancariaId(contaId)
                .extratoItemId(c.item().id()).movimentoId(c.movimento().id())
                .dataExtrato(c.item().data()).historicoExtrato(truncar(c.item().historico(), 255)).valorExtrato(c.item().valor())
                .dataMovimento(c.movimento().data()).historicoMovimento(truncar(c.movimento().historico(), 255)).valorMovimento(c.movimento().valor())
                .pontuacao(c.pontuacao()).pontuacaoValor(c.pontuacaoValor()).pontuacaoData(c.pontuacaoData()).pontuacaoTexto(c.pontuacaoTexto())
                .justificativa(e.justificativa()).desempateModelo(e.desempateModelo()).situacao(SituacaoSugestao.PROPOSTA).build();
    }

    private ConciliacaoSugestao daEmpresa(Long empresaId, Long id) {
        return sugestoes.findByIdAndEmpresaId(id, empresaId)
                .orElseThrow(() -> new BusinessException(AgentesErrorCode.SUGESTAO_NAO_ENCONTRADA));
    }

    private static void exigirProposta(ConciliacaoSugestao s) {
        if (s.getSituacao() != SituacaoSugestao.PROPOSTA) {
            throw new BusinessException(AgentesErrorCode.SUGESTAO_SITUACAO_INVALIDA);
        }
    }

    private static String truncar(String texto, int max) {
        return texto == null || texto.length() <= max ? texto : texto.substring(0, max - 1) + "…";
    }
}
