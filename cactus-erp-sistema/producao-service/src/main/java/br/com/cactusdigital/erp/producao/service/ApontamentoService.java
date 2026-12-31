package br.com.cactusdigital.erp.producao.service;

import br.com.cactusdigital.erp.producao.client.Contabilidade;
import br.com.cactusdigital.erp.producao.client.ProdutoCatalogo;
import br.com.cactusdigital.erp.producao.dto.ApontamentoRequest;
import br.com.cactusdigital.erp.producao.dto.ApontamentoResponse;
import br.com.cactusdigital.erp.producao.entity.Apontamento;
import br.com.cactusdigital.erp.producao.entity.OrdemProducao;
import br.com.cactusdigital.erp.producao.entity.OrdemProducaoOperacao;
import br.com.cactusdigital.erp.producao.entity.SituacaoApontamento;
import br.com.cactusdigital.erp.producao.entity.SituacaoOrdem;
import br.com.cactusdigital.erp.producao.exception.ProducaoErrorCode;
import br.com.cactusdigital.erp.producao.mapper.OrdemMapper;
import br.com.cactusdigital.erp.producao.repository.ApontamentoRepository;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.Hibernate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * O apontamento é gravado antes de falar com o estoque (os ids são a chave de idempotência dos movimentos) e só então
 * processado fora da transação, com a ordem marcada. A recusa do estoque é devolvida depois do commit, para que a
 * compensação fique gravada.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ApontamentoService {

    private final ApontamentoRepository repository;
    private final OrdemProducaoService ordemService;
    private final SagaProducao saga;
    private final ContabilizacaoProducao contabilizacao;
    private final OrdemMapper mapper;
    private final TransactionTemplate transacao;
    private final CentroTrabalhoService centros;
    private final ProdutoCatalogo catalogo;

    private static final Duration ESPERA_INICIAL = Duration.ofMinutes(1);

    public ApontamentoResponse apontar(Long ordemId, ApontamentoRequest request) {
        Long id = transacao.execute(status -> registrar(ordemId, request));
        return processar(ordemId, id);
    }

    /** Retoma um lançamento interrompido (apontamento ou estorno). */
    public ApontamentoResponse reprocessar(Long ordemId, Long apontamentoId) {
        return processar(ordemId, apontamentoId);
    }

    public ApontamentoResponse estornar(Long ordemId, Long apontamentoId) {
        transacao.executeWithoutResult(status -> {
            ordemService.exigirSemTransicao(ordemService.travar(ordemId));
            Apontamento apontamento = entidade(ordemId, apontamentoId);
            if (apontamento.getSituacao() == SituacaoApontamento.CONCLUIDO) {
                ordemService.exigirSemPendencia(ordemId);
                apontamento.setSituacao(SituacaoApontamento.ESTORNANDO);
            } else if (apontamento.getSituacao() != SituacaoApontamento.ESTORNADO) {
                throw new BusinessException(ProducaoErrorCode.ORDEM_SITUACAO_INVALIDA,
                        "Só apontamentos concluídos podem ser estornados");
            }
        });
        return processar(ordemId, apontamentoId);
    }

    private Long registrar(Long ordemId, ApontamentoRequest request) {
        OrdemProducao ordem = ordemService.travar(ordemId);
        var existente = repository.findByOrdemIdAndChave(ordemId, request.chave());
        if (existente.isPresent()) {
            return existente.get().getId();
        }
        ordemService.exigirSemTransicao(ordem);
        if (ordem.getSituacao() != SituacaoOrdem.LIBERADA && ordem.getSituacao() != SituacaoOrdem.EM_PRODUCAO) {
            throw new BusinessException(ProducaoErrorCode.ORDEM_SITUACAO_INVALIDA);
        }
        ordemService.exigirSemPendencia(ordemId);
        BigDecimal refugo = request.quantidadeRefugo() != null ? request.quantidadeRefugo() : BigDecimal.ZERO;
        BigDecimal processada = request.quantidadeBoa().add(refugo);
        boolean semMotivo = refugo.signum() > 0 && (request.motivoRefugo() == null || request.motivoRefugo().isBlank());
        if (processada.signum() <= 0 || semMotivo) {
            throw new BusinessException(ProducaoErrorCode.APONTAMENTO_INVALIDO);
        }
        Apontamento apontamento = new Apontamento();
        apontamento.setOrdem(ordem);
        apontamento.setChave(request.chave());
        apontamento.setQuantidadeBoa(request.quantidadeBoa());
        apontamento.setQuantidadeRefugo(refugo);
        apontamento.setMotivoRefugo(request.motivoRefugo());
        String lote = request.lote() == null || request.lote().isBlank() ? null : request.lote().trim();
        if (lote == null && request.validade() != null) {
            lote = "OP" + ordemId + "-" + LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);
        }
        apontamento.setLoteCodigo(lote);
        apontamento.setLoteValidade(request.validade());
        consumos(ordem, request, processada).forEach((produtoId, quantidade) -> {
            BigDecimal arredondada = quantidade.setScale(6, RoundingMode.HALF_UP);
            if (arredondada.signum() > 0) {
                apontamento.adicionarConsumo(produtoId, arredondada);
            }
        });
        horas(ordem, apontamento, request, processada);
        coprodutos(ordem, apontamento, request);
        return repository.save(apontamento).getId();
    }

    private static void coprodutos(OrdemProducao ordem, Apontamento apontamento, ApontamentoRequest request) {
        if (request.coprodutos() == null || request.coprodutos().isEmpty()) {
            return;
        }
        Set<Long> produtos = new HashSet<>();
        produtos.add(ordem.getProdutoId());
        BigDecimal soma = BigDecimal.ZERO;
        for (var c : request.coprodutos()) {
            BigDecimal percentual = c.percentualCusto() != null ? c.percentualCusto() : BigDecimal.ZERO;
            soma = soma.add(percentual);
            if (!produtos.add(c.produtoId())) {
                throw new BusinessException(ProducaoErrorCode.COPRODUTO_INVALIDO);
            }
            apontamento.adicionarCoproduto(c.produtoId(), c.quantidade(), percentual);
        }
        // o produto da ordem sempre fica com alguma parte do custo, e sem quantidade boa não há o que ratear
        if (soma.compareTo(BigDecimal.valueOf(100)) >= 0 || request.quantidadeBoa().signum() <= 0) {
            throw new BusinessException(ProducaoErrorCode.COPRODUTO_INVALIDO);
        }
    }

    private void horas(OrdemProducao ordem, Apontamento apontamento, ApontamentoRequest request, BigDecimal processada) {
        Map<Long, BigDecimal> previstos = new LinkedHashMap<>();
        Map<Long, OrdemProducaoOperacao> roteiro = new LinkedHashMap<>();
        ordem.getOperacoes().forEach(o -> {
            previstos.merge(o.getCentro().getId(), o.getMinutosPrevistos(), BigDecimal::add);
            roteiro.put(o.getCentro().getId(), o);
        });
        Map<Long, BigDecimal> minutos = new LinkedHashMap<>();
        if (request.horas() != null && !request.horas().isEmpty()) {
            request.horas().forEach(h -> minutos.merge(h.centroId(), h.minutos(), BigDecimal::add));
        } else {
            previstos.forEach((centro, previsto) -> minutos.put(centro, previsto.multiply(processada)
                    .divide(ordem.getQuantidadePlanejada(), MathContext.DECIMAL64)));
        }
        BigDecimal total = BigDecimal.ZERO;
        for (var entrada : minutos.entrySet()) {
            BigDecimal tempo = entrada.getValue().setScale(4, RoundingMode.HALF_UP);
            if (tempo.signum() <= 0) {
                continue;
            }
            var centro = centros.entidade(entrada.getKey(), ordem.getEmpresaId());
            OrdemProducaoOperacao prevista = roteiro.get(entrada.getKey());
            BigDecimal custoHora = prevista != null ? prevista.getCustoHora() : centro.getCustoHora();
            apontamento.adicionarHora(centro, tempo, custoHora,
                    prevista != null ? prevista.getCustoMaquinaHora() : centro.getCustoMaquinaHora(),
                    prevista != null ? prevista.getCustoIndiretoHora() : centro.getCustoIndiretoHora());
            total = total.add(CustoHora.custo(tempo, custoHora));
        }
        apontamento.setCustoOperacao(total);
    }

    private static Map<Long, BigDecimal> consumos(OrdemProducao ordem, ApontamentoRequest request, BigDecimal processada) {
        Map<Long, BigDecimal> consumos = new LinkedHashMap<>();
        if (request.consumos() != null && !request.consumos().isEmpty()) {
            request.consumos().forEach(c -> consumos.merge(c.produtoId(), c.quantidade(), BigDecimal::add));
            return consumos;
        }
        ordem.getMateriais().forEach(m -> consumos.put(m.getProdutoId(), m.getQuantidadePrevista()
                .multiply(processada).divide(ordem.getQuantidadePlanejada(), MathContext.DECIMAL64)));
        return consumos;
    }

    private record Carga(OrdemProducao ordem, Apontamento apontamento, Instant marca, SituacaoApontamento antes,
            SituacaoOrdem ordemAntes) {
    }

    private ApontamentoResponse processar(Long ordemId, Long apontamentoId) {
        Carga carga = transacao.execute(status -> carregar(ordemId, apontamentoId));
        CustoAcabado custo = null;
        if (carga.marca() != null) {
            BusinessException recusa;
            try {
                // fora da transação: o estoque não retém conexão nem a trava da ordem (a marca segura o resto)
                recusa = saga.executar(carga.ordem(), carga.apontamento());
                transacao.executeWithoutResult(status -> gravar(carga));
            } catch (RuntimeException falha) {
                liberar(carga, falha);
                throw falha;
            }
            if (recusa != null) {
                throw recusa;
            }
            // só na conclusão: reprocessar um lançamento antigo não pode sobrescrever um custo mais novo
            if (carga.antes() == SituacaoApontamento.PENDENTE
                    && carga.apontamento().getSituacao() == SituacaoApontamento.CONCLUIDO) {
                custo = CustoAcabado.de(carga.ordem(), carga.apontamento());
            }
        }
        gravarCusto(custo);
        return contabilizar(ordemId, apontamentoId);
    }

    /** Também usado pelo {@link ReenvioContabil}: repetir é seguro, o receptor é idempotente por origem. */
    ApontamentoResponse contabilizar(Long ordemId, Long apontamentoId) {
        ContabilizacaoProducao.Fato fato = transacao.execute(
                status -> ContabilizacaoProducao.Fato.de(entidade(ordemId, apontamentoId)));
        // fora da transação: a contabilidade não segura a trava da ordem
        boolean contabil = fato.situacao() == SituacaoApontamento.CONCLUIDO
                || fato.situacao() == SituacaoApontamento.ESTORNADO;
        String aviso = contabil ? contabilizacao.sincronizar(fato) : null;
        return transacao.execute(status -> {
            Apontamento apontamento = entidade(ordemId, apontamentoId);
            // se a situação mudou durante o envio, a marca fica e o reenvio acerta a contabilidade
            if (contabil && apontamento.getSituacao() == fato.situacao()) {
                apontamento.setAvisoContabil(aviso);
                reagendar(apontamento, aviso);
            }
            return mapper.apontamento(apontamento);
        });
    }

    /** 1 min dobrando até 1 h, sem desistir. */
    private static void reagendar(Apontamento apontamento, String aviso) {
        if (aviso == null || !aviso.contains(Contabilidade.REENVIO)) {
            apontamento.setContabilProxima(null);
            apontamento.setContabilTentativas(0);
            return;
        }
        long minutos = Math.min(60, 1L << Math.min(apontamento.getContabilTentativas(), 6));
        apontamento.setContabilTentativas(apontamento.getContabilTentativas() + 1);
        apontamento.setContabilProxima(Instant.now().plus(minutos, ChronoUnit.MINUTES));
    }

    /** Sem marca quando não há o que lançar no estoque. */
    private Carga carregar(Long ordemId, Long apontamentoId) {
        OrdemProducao ordem = ordemService.travar(ordemId);
        Apontamento apontamento = entidade(ordemId, apontamentoId);
        SituacaoApontamento situacao = apontamento.getSituacao();
        Instant marca = null;
        if (situacao == SituacaoApontamento.PENDENTE || situacao == SituacaoApontamento.ESTORNANDO) {
            ordemService.exigirSemTransicao(ordem);
            marca = Instant.now().truncatedTo(ChronoUnit.MICROS);
            ordem.setTransicaoIniciadaEm(marca);
            Hibernate.initialize(apontamento.getConsumos());
            Hibernate.initialize(apontamento.getCoprodutos());
        }
        return new Carga(ordem, apontamento, marca, situacao, ordem.getSituacao());
    }

    /** Copia para os registros atuais o que a saga mudou nos objetos soltos. */
    private void gravar(Carga carga) {
        OrdemProducao lancada = carga.ordem();
        Apontamento lancado = carga.apontamento();
        OrdemProducao ordem = ordemService.travar(lancada.getId());
        if (!carga.marca().equals(ordem.getTransicaoIniciadaEm())) {
            // a marca venceu e outra operação assumiu; os movimentos são idempotentes, o reprocesso os reaproveita
            throw new ConflictException(ProducaoErrorCode.ORDEM_TRANSICAO_EM_ANDAMENTO);
        }
        Apontamento apontamento = entidade(lancada.getId(), lancado.getId());
        apontamento.setSituacao(lancado.getSituacao());
        if (lancado.getSituacao() == SituacaoApontamento.CONCLUIDO
                || lancado.getSituacao() == SituacaoApontamento.ESTORNADO) {
            // mesma transação da mudança: se o processo cair antes de enviar, o reenvio pega
            apontamento.setContabilProxima(Instant.now().plus(ESPERA_INICIAL));
            apontamento.setContabilTentativas(0);
        }
        apontamento.setMensagem(lancado.getMensagem());
        apontamento.setCustoMaterial(lancado.getCustoMaterial());
        apontamento.setCustoCompleto(lancado.isCustoCompleto());
        apontamento.setLoteId(lancado.getLoteId());
        apontamento.setMovimentoEntradaId(lancado.getMovimentoEntradaId());
        apontamento.getConsumos().forEach(c -> lancado.getConsumos().stream()
                .filter(l -> l.getId().equals(c.getId())).findFirst().ifPresent(l -> {
                    c.setMovimentoId(l.getMovimentoId());
                    c.setCustoUnitario(l.getCustoUnitario());
                    c.setLotes(l.getLotes());
                }));
        apontamento.getCoprodutos().forEach(c -> lancado.getCoprodutos().stream()
                .filter(l -> l.getId().equals(c.getId())).findFirst().ifPresent(l -> {
                    c.setCustoUnitario(l.getCustoUnitario());
                    c.setMovimentoId(l.getMovimentoId());
                }));
        ordem.setQuantidadeProduzida(lancada.getQuantidadeProduzida());
        ordem.setQuantidadeRefugo(lancada.getQuantidadeRefugo());
        if (lancada.getSituacao() != carga.ordemAntes()) {
            ordem.setSituacao(lancada.getSituacao());
        }
        ordem.setTransicaoIniciadaEm(null);
    }

    private void liberar(Carga carga, RuntimeException falha) {
        try {
            transacao.executeWithoutResult(status -> {
                OrdemProducao ordem = ordemService.travar(carga.ordem().getId());
                if (carga.marca().equals(ordem.getTransicaoIniciadaEm())) {
                    ordem.setTransicaoIniciadaEm(null);
                }
            });
        } catch (RuntimeException aoLiberar) {
            falha.addSuppressed(aoLiberar); // a marca expira sozinha
        }
    }

    private record CustoAcabado(Long produtoId, BigDecimal unitario) {

        /** {@code null} sem quantidade boa ou com insumo sem custo: custo parcial não vai para o cadastro. */
        static CustoAcabado de(OrdemProducao ordem, Apontamento apontamento) {
            BigDecimal total = apontamento.custoPrincipal();
            if (!apontamento.isCustoCompleto() || apontamento.getQuantidadeBoa().signum() <= 0 || total.signum() <= 0) {
                return null;
            }
            return new CustoAcabado(ordem.getProdutoId(),
                    total.divide(apontamento.getQuantidadeBoa(), 6, RoundingMode.HALF_UP));
        }
    }

    /** Melhor esforço: a produção já está no estoque, o cadastro fora do ar não a desfaz. */
    private void gravarCusto(CustoAcabado custo) {
        if (custo == null) {
            return;
        }
        try {
            catalogo.atualizarCusto(custo.produtoId(), custo.unitario());
        } catch (BusinessException e) {
            log.warn("Custo do produto {} não atualizado no cadastro: {}", custo.produtoId(), e.getMessage());
        }
    }

    private Apontamento entidade(Long ordemId, Long apontamentoId) {
        return repository.findById(apontamentoId)
                .filter(a -> a.getOrdem().getId().equals(ordemId))
                .orElseThrow(() -> NotFoundException.of("Apontamento", apontamentoId));
    }
}
