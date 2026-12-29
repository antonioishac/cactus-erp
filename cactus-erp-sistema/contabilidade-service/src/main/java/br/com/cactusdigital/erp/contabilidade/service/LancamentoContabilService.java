package br.com.cactusdigital.erp.contabilidade.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.common.jpa.PaginatedFetchSupport;
import br.com.cactusdigital.erp.contabilidade.dto.EstornarLancamentoRequest;
import br.com.cactusdigital.erp.contabilidade.dto.LancamentoContabilRequest;
import br.com.cactusdigital.erp.contabilidade.dto.LancamentoContabilResponse;
import br.com.cactusdigital.erp.contabilidade.dto.PartidaContabilRequest;
import br.com.cactusdigital.erp.contabilidade.entity.CentroCusto;
import br.com.cactusdigital.erp.contabilidade.entity.EventoContabil;
import br.com.cactusdigital.erp.contabilidade.entity.LancamentoContabil;
import br.com.cactusdigital.erp.contabilidade.entity.OrigemLancamentoContabil;
import br.com.cactusdigital.erp.contabilidade.entity.PartidaContabil;
import br.com.cactusdigital.erp.contabilidade.entity.PlanoConta;
import br.com.cactusdigital.erp.contabilidade.entity.SituacaoLancamentoContabil;
import br.com.cactusdigital.erp.contabilidade.entity.TipoPartida;
import br.com.cactusdigital.erp.contabilidade.exception.ContabilidadeErrorCode;
import br.com.cactusdigital.erp.contabilidade.mapper.ContabilidadeMapper;
import br.com.cactusdigital.erp.contabilidade.repository.LancamentoContabilRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * O coração do módulo — lançamento contábil (Livro Diário) com partida dobrada validada
 * no servidor, nunca só confiada ao cliente ("não podemos admitir erros" é literal: um
 * lançamento desbalanceado corrompe Balancete/Razão/SPED ECD gerados a partir dele).
 * Imutável depois de lançado — sem {@code PUT}, só {@link #estornar}, mesmo critério de
 * {@code EstoqueMovimento}/{@code DocumentoVersao}/{@code BaixaContaReceber}.
 */
@Service
@RequiredArgsConstructor
public class LancamentoContabilService {

    private final LancamentoContabilRepository repository;
    private final PlanoContaService planoContaService;
    private final CentroCustoService centroCustoService;
    private final ContabilidadeMapper mapper;

    @Transactional(readOnly = true)
    public Page<LancamentoContabilResponse> listar(Long empresaId, LocalDate dataInicio, LocalDate dataFim, Pageable pageable) {
        Page<LancamentoContabil> pagina = (dataInicio != null && dataFim != null)
                ? repository.findByEmpresaIdAndDataLancamentoBetween(empresaId, dataInicio, dataFim, pageable)
                : repository.findByEmpresaId(empresaId, pageable);

        return PaginatedFetchSupport.comColecoesCarregadas(
                pagina, LancamentoContabil::getId, repository::buscarComPartidas, mapper::toResponse);
    }

    @Transactional(readOnly = true)
    public LancamentoContabilResponse buscarPorId(Long id) {
        return mapper.toResponse(buscarEntidade(id));
    }

    @Transactional
    public LancamentoContabilResponse criar(LancamentoContabilRequest request) {
        return criar(request, OrigemLancamentoContabil.MANUAL, null, null);
    }

    /** Caminho único de criação (manual ou automático): mesma validação de partida dobrada e de contas. */
    @Transactional
    public LancamentoContabilResponse criar(LancamentoContabilRequest request, OrigemLancamentoContabil origemTipo,
                                            Long origemId, EventoContabil evento) {
        return criar(request, origemTipo, origemId, evento, null);
    }

    @Transactional
    public LancamentoContabilResponse criar(LancamentoContabilRequest request, OrigemLancamentoContabil origemTipo,
                                            Long origemId, EventoContabil evento, BigDecimal valorEvento) {
        if (request.partidas().size() < 2) {
            throw new BusinessException(ContabilidadeErrorCode.LANCAMENTO_PARTIDAS_INSUFICIENTES);
        }
        validarPartidaDobrada(request.partidas());

        LancamentoContabil lancamento = LancamentoContabil.builder()
                .empresaId(request.empresaId())
                .dataLancamento(request.dataLancamento())
                .historico(request.historico())
                .numeroDocumento(request.numeroDocumento())
                .origemTipo(origemTipo)
                .origemId(origemId)
                .eventoContabil(evento)
                .valorEvento(valorEvento)
                .build();

        request.partidas().stream()
                .map(partidaRequest -> construirPartida(lancamento, request.empresaId(), partidaRequest))
                .forEach(lancamento.getPartidas()::add);

        return mapper.toResponse(repository.save(lancamento));
    }

    /**
     * Estorno = um NOVO lançamento com as partidas invertidas (débito↔crédito), nunca uma edição/exclusão do
     * original, que é só marcado {@code ESTORNADO}. Com estornos parciais anteriores, reverte só o que sobrou.
     */
    @Transactional
    public LancamentoContabilResponse estornar(Long id, EstornarLancamentoRequest request) {
        repository.travar(id);
        LancamentoContabil original = buscarEntidade(id);
        if (original.getSituacao() == SituacaoLancamentoContabil.ESTORNADO) {
            throw new ConflictException(ContabilidadeErrorCode.LANCAMENTO_JA_ESTORNADO);
        }
        if (original.getEstornoDeId() != null) {
            throw new BusinessException(ContabilidadeErrorCode.LANCAMENTO_E_UM_ESTORNO);
        }
        // Duas requisições passam pelas conferências acima; só uma consegue marcar o original.
        if (repository.marcarEstornado(id) == 0) {
            throw new ConflictException(ContabilidadeErrorCode.LANCAMENTO_JA_ESTORNADO);
        }

        List<LancamentoContabil> parciais = repository.findByEstornoDeId(id);
        LancamentoContabil estorno = novoEstorno(original,
                "Estorno de #%d (%s) — %s".formatted(original.getId(), original.getHistorico(), request.motivo()));
        if (parciais.isEmpty()) {
            original.getPartidas().forEach(p -> adicionar(estorno, p, inverterTipo(p.getTipoPartida()), p.getValor()));
        } else {
            Map<Chave, BigDecimal> estornado = estornado(parciais);
            somar(original.getPartidas()).forEach((chave, saldo) -> adicionar(estorno, saldo.partida(),
                    inverterTipo(chave.tipo()), saldo.valor().subtract(estornado.getOrDefault(chave, BigDecimal.ZERO))));
        }

        // sem nada a reverter, o último parcial é o que encerra o original
        LancamentoContabil estornoSalvo = estorno.getPartidas().isEmpty()
                ? parciais.get(parciais.size() - 1) : repository.save(estorno);
        original.setSituacao(SituacaoLancamentoContabil.ESTORNADO);
        original.setEstornadoPorId(estornoSalvo.getId());

        return mapper.toResponse(estornoSalvo);
    }

    /**
     * Estorno parcial: deixa revertida, no acumulado, a fração {@code (valor do evento - valorFinal) / valor do
     * evento} de cada partida. O original segue {@code LANCADO} e o lançamento novo (datado de hoje) aponta para
     * ele. Repetir o mesmo valor, ou um maior atrasado, não gera nada. O chamador já travou o original.
     */
    Optional<LancamentoContabilResponse> estornarParcial(LancamentoContabil original, BigDecimal valorFinal, String motivo) {
        Map<Chave, Saldo> bruto = somar(original.getPartidas());
        BigDecimal valorEvento = original.getValorEvento() != null ? original.getValorEvento()
                : somarLado(bruto, TipoPartida.DEBITO);
        if (valorFinal.compareTo(valorEvento) >= 0) {
            return Optional.empty();
        }
        BigDecimal revertido = valorEvento.subtract(valorFinal);
        Map<Chave, BigDecimal> estornado = estornado(repository.findByEstornoDeId(original.getId()));

        LancamentoContabil estorno = novoEstorno(original,
                "Estorno parcial de #%d (%s) — %s".formatted(original.getId(), original.getHistorico(), motivo));
        BigDecimal aReverter = BigDecimal.ZERO;
        for (TipoPartida lado : TipoPartida.values()) {
            List<Chave> chaves = bruto.keySet().stream().filter(c -> c.tipo() == lado).toList();
            // o centavo de arredondamento fica na última partida de cada lado, que assim continua batendo
            BigDecimal resto = somarLado(bruto, lado).multiply(revertido).divide(valorEvento, 2, RoundingMode.HALF_UP);
            for (int i = 0; i < chaves.size(); i++) {
                Saldo saldo = bruto.get(chaves.get(i));
                BigDecimal alvo = i == chaves.size() - 1 ? resto
                        : saldo.valor().multiply(revertido).divide(valorEvento, 2, RoundingMode.DOWN);
                resto = resto.subtract(alvo);
                BigDecimal delta = alvo.subtract(estornado.getOrDefault(chaves.get(i), BigDecimal.ZERO));
                if (lado == TipoPartida.DEBITO) {
                    aReverter = aReverter.add(delta);
                }
                adicionar(estorno, saldo.partida(), inverterTipo(lado), delta);
            }
        }
        if (aReverter.signum() <= 0) {
            return Optional.empty();
        }
        return Optional.of(mapper.toResponse(repository.save(estorno)));
    }

    private static LancamentoContabil novoEstorno(LancamentoContabil original, String historico) {
        return LancamentoContabil.builder()
                .empresaId(original.getEmpresaId())
                .dataLancamento(LocalDate.now())
                .historico(historico.length() > 250 ? historico.substring(0, 250) : historico)
                .numeroDocumento(original.getNumeroDocumento())
                .origemTipo(original.getOrigemTipo())
                .origemId(original.getOrigemId())
                .estornoDeId(original.getId())
                .build();
    }

    /** Valor zero é ignorado; negativo (sobra de arredondamento) entra no lado oposto. */
    private static void adicionar(LancamentoContabil estorno, PartidaContabil modelo, TipoPartida tipo, BigDecimal valor) {
        if (valor.signum() == 0) {
            return;
        }
        estorno.getPartidas().add(PartidaContabil.builder()
                .lancamentoContabil(estorno)
                .conta(modelo.getConta())
                .centroCusto(modelo.getCentroCusto())
                .tipoPartida(valor.signum() > 0 ? tipo : inverterTipo(tipo))
                .valor(valor.abs())
                .historicoComplementar(modelo.getHistoricoComplementar())
                .build());
    }

    private record Chave(Long contaId, Long centroCustoId, TipoPartida tipo) {
        static Chave de(PartidaContabil p, TipoPartida tipo) {
            return new Chave(p.getConta() == null ? null : p.getConta().getId(),
                    p.getCentroCusto() == null ? null : p.getCentroCusto().getId(), tipo);
        }
    }

    private record Saldo(PartidaContabil partida, BigDecimal valor) {
    }

    private static Map<Chave, Saldo> somar(List<PartidaContabil> partidas) {
        Map<Chave, Saldo> saldos = new LinkedHashMap<>();
        partidas.forEach(p -> saldos.merge(Chave.de(p, p.getTipoPartida()), new Saldo(p, p.getValor()),
                (a, b) -> new Saldo(a.partida(), a.valor().add(b.valor()))));
        return saldos;
    }

    /** Quanto de cada partida original já foi revertido (a chave usa o lado do original). */
    private static Map<Chave, BigDecimal> estornado(List<LancamentoContabil> estornos) {
        Map<Chave, BigDecimal> total = new LinkedHashMap<>();
        estornos.forEach(e -> e.getPartidas().forEach(p ->
                total.merge(Chave.de(p, inverterTipo(p.getTipoPartida())), p.getValor(), BigDecimal::add)));
        return total;
    }

    private static BigDecimal somarLado(Map<Chave, Saldo> saldos, TipoPartida lado) {
        return saldos.entrySet().stream().filter(e -> e.getKey().tipo() == lado)
                .map(e -> e.getValue().valor()).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    LancamentoContabil buscarEntidade(Long id) {
        return repository.findById(id).orElseThrow(() -> NotFoundException.of("Lançamento contábil", id));
    }

    private static TipoPartida inverterTipo(TipoPartida tipo) {
        return switch (tipo) {
            case DEBITO -> TipoPartida.CREDITO;
            case CREDITO -> TipoPartida.DEBITO;
        };
    }

    /** Soma exata (sem tolerância de arredondamento) — contabilidade não admite "quase bater". */
    private void validarPartidaDobrada(List<PartidaContabilRequest> partidas) {
        BigDecimal totalDebito = somarPorTipo(partidas, TipoPartida.DEBITO);
        BigDecimal totalCredito = somarPorTipo(partidas, TipoPartida.CREDITO);
        if (totalDebito.compareTo(totalCredito) != 0) {
            throw new BusinessException(ContabilidadeErrorCode.LANCAMENTO_PARTIDA_DOBRADA_DIVERGENTE,
                    "Soma dos débitos (%s) é diferente da soma dos créditos (%s)".formatted(totalDebito, totalCredito));
        }
    }

    private static BigDecimal somarPorTipo(List<PartidaContabilRequest> partidas, TipoPartida tipo) {
        return partidas.stream()
                .filter(partida -> partida.tipoPartida() == tipo)
                .map(PartidaContabilRequest::valor)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private PartidaContabil construirPartida(LancamentoContabil lancamento, Long empresaId, PartidaContabilRequest request) {
        PlanoConta conta = planoContaService.buscarEntidade(request.contaId());
        if (!conta.getEmpresaId().equals(empresaId)) {
            throw new BusinessException(ContabilidadeErrorCode.PLANO_CONTA_DE_OUTRA_EMPRESA);
        }
        if (!conta.isContaAnalitica()) {
            throw new BusinessException(ContabilidadeErrorCode.PLANO_CONTA_NAO_ANALITICA_PARA_LANCAMENTO);
        }

        CentroCusto centroCusto = null;
        if (request.centroCustoId() != null) {
            centroCusto = centroCustoService.buscarEntidade(request.centroCustoId());
            if (!centroCusto.getEmpresaId().equals(empresaId)) {
                throw new BusinessException(ContabilidadeErrorCode.CENTRO_CUSTO_DE_OUTRA_EMPRESA);
            }
        }

        return PartidaContabil.builder()
                .lancamentoContabil(lancamento)
                .conta(conta)
                .centroCusto(centroCusto)
                .tipoPartida(request.tipoPartida())
                .valor(request.valor())
                .historicoComplementar(request.historicoComplementar())
                .build();
    }
}
