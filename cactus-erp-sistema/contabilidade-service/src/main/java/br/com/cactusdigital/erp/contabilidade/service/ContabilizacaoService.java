package br.com.cactusdigital.erp.contabilidade.service;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.contabilidade.dto.ContabilizarEventoRequest;
import br.com.cactusdigital.erp.contabilidade.dto.LancamentoContabilRequest;
import br.com.cactusdigital.erp.contabilidade.dto.PartidaContabilRequest;
import br.com.cactusdigital.erp.contabilidade.dto.ResultadoContabilizacao;
import br.com.cactusdigital.erp.contabilidade.entity.RegraContabilizacao;
import br.com.cactusdigital.erp.contabilidade.entity.SituacaoLancamentoContabil;
import br.com.cactusdigital.erp.contabilidade.entity.TipoPartida;
import br.com.cactusdigital.erp.contabilidade.exception.ContabilidadeErrorCode;
import br.com.cactusdigital.erp.contabilidade.mapper.ContabilidadeMapper;
import br.com.cactusdigital.erp.contabilidade.repository.LancamentoContabilRepository;
import br.com.cactusdigital.erp.contabilidade.repository.RegraContabilizacaoRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Motor de contabilização automática: aplica a regra ativa do evento e gera o lançamento via
 * {@link LancamentoContabilService} (mesma validação de partida dobrada do lançamento manual).
 * Idempotente por (empresa, evento, origemId): reenviar o mesmo evento devolve o lançamento já
 * Regras com partidas filhas são rateadas por {@link RateioPartidasCalculator}; sem elas vale o par antigo.
 * Idempotente: reenviar o mesmo evento devolve o lançamento já
 * gerado, sem duplicar (o índice único {@code uk_lancamento_evento_origem} é a barreira final
 * contra corrida entre duas requisições simultâneas).
 */
@Service
@RequiredArgsConstructor
public class ContabilizacaoService {

    private final RegraContabilizacaoRepository regraRepository;
    private final LancamentoContabilRepository lancamentoRepository;
    private final LancamentoContabilService lancamentoService;
    private final ContabilidadeMapper mapper;
    private final RateioPartidasCalculator rateioCalculator;

    @Transactional
    public ResultadoContabilizacao contabilizar(ContabilizarEventoRequest request) {
        var existente = lancamentoRepository.findByEmpresaIdAndEventoContabilAndOrigemId(
                request.empresaId(), request.evento(), request.origemId());
        if (existente.isPresent()) {
            // Origem já estornada NÃO volta a ser contabilizada (ver ContabilizacaoEstornoService).
            if (existente.get().getSituacao() == SituacaoLancamentoContabil.ESTORNADO) {
                throw new ConflictException(ContabilidadeErrorCode.LANCAMENTO_ORIGEM_JA_ESTORNADA);
            }
            return new ResultadoContabilizacao(mapper.toResponse(existente.get()), false);
        }

        RegraContabilizacao regra = regraRepository
                .findByEmpresaIdAndEventoAndSituacao(request.empresaId(), request.evento(), Situacao.ATIVO)
                .orElseThrow(() -> new BusinessException(ContabilidadeErrorCode.REGRA_CONTABILIZACAO_NAO_ENCONTRADA));

        var lancamento = lancamentoService.criar(montarLancamento(request, regra),
                request.evento().origem(), request.origemId(), request.evento(), request.valor());
        return new ResultadoContabilizacao(lancamento, true);
    }

    private LancamentoContabilRequest montarLancamento(ContabilizarEventoRequest request, RegraContabilizacao regra) {
        List<PartidaContabilRequest> partidas = regra.getPartidas().isEmpty()
                ? partidasDoParSimples(regra, request)
                : rateioCalculator.ratear(regra.getPartidas(), request);
        return new LancamentoContabilRequest(request.empresaId(), request.dataLancamento(),
                montarHistorico(regra.getHistoricoModelo(), request), request.numeroDocumento(), partidas);
    }

    /** Regras antigas (sem partidas filhas): 1 débito e 1 crédito pelo valor total, com o mesmo centro de custo. */
    private static List<PartidaContabilRequest> partidasDoParSimples(RegraContabilizacao regra, ContabilizarEventoRequest request) {
        Long centroCustoId = regra.getCentroCusto() == null ? null : regra.getCentroCusto().getId();
        return List.of(
                new PartidaContabilRequest(regra.getContaDebito().getId(), centroCustoId, TipoPartida.DEBITO, request.valor(), null),
                new PartidaContabilRequest(regra.getContaCredito().getId(), centroCustoId, TipoPartida.CREDITO, request.valor(), null));
    }

    /** Substitui {evento}, {origemId} e {documento}; trunca em 250 (limite da coluna). */
    static String montarHistorico(String modelo, ContabilizarEventoRequest request) {
        String historico = modelo
                .replace("{evento}", request.evento().name())
                .replace("{origemId}", String.valueOf(request.origemId()))
                .replace("{documento}", request.numeroDocumento() == null ? "" : request.numeroDocumento());
        return historico.length() > 250 ? historico.substring(0, 250) : historico;
    }
}
