package br.com.cactusdigital.erp.contabilidade.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.contabilidade.dto.AjustarEventoRequest;
import br.com.cactusdigital.erp.contabilidade.dto.EstornarEventoRequest;
import br.com.cactusdigital.erp.contabilidade.dto.EstornarLancamentoRequest;
import br.com.cactusdigital.erp.contabilidade.dto.ResultadoContabilizacao;
import br.com.cactusdigital.erp.contabilidade.entity.LancamentoContabil;
import br.com.cactusdigital.erp.contabilidade.entity.SituacaoLancamentoContabil;
import br.com.cactusdigital.erp.contabilidade.exception.ContabilidadeErrorCode;
import br.com.cactusdigital.erp.contabilidade.mapper.ContabilidadeMapper;
import br.com.cactusdigital.erp.contabilidade.repository.LancamentoContabilRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Estorno por evento de negócio: localiza o lançamento gerado por (empresa, evento, origemId)
 * e delega o estorno a {@link LancamentoContabilService#estornar} (partidas invertidas).
 *
 * <p>Idempotente: origem já estornada devolve o estorno existente (criado=false). Sem lançamento
 * de origem lança 422 {@code LANCAMENTO_ORIGEM_NAO_CONTABILIZADA} (os clientes tratam como
 * "nada a estornar"). O estorno não copia {@code evento_contabil}, logo não colide com o
 * índice único {@code uk_lancamento_evento_origem}.
 *
 * <p>Devolução parcial usa {@link #ajustar}: estorno proporcional, sem recontabilizar.
 *
 * <p><b>Regra de recontabilização:</b> uma origem estornada NÃO pode ser contabilizada de novo
 * (409 em {@link ContabilizacaoService#contabilizar}) — o original continua ocupando o índice
 * único e reaproveitá-lo geraria um segundo lançamento ambíguo para a mesma origem. Correção
 * posterior deve ser feita por lançamento manual, deixando rastro explícito no Livro Diário.
 */
@Service
@RequiredArgsConstructor
public class ContabilizacaoEstornoService {

    private final LancamentoContabilRepository lancamentoRepository;
    private final LancamentoContabilService lancamentoService;
    private final ContabilidadeMapper mapper;

    @Transactional
    public ResultadoContabilizacao estornar(EstornarEventoRequest request) {
        LancamentoContabil original = lancamentoRepository.travarPorOrigem(
                        request.empresaId(), request.evento(), request.origemId())
                .orElseThrow(() -> new BusinessException(ContabilidadeErrorCode.LANCAMENTO_ORIGEM_NAO_CONTABILIZADA));

        if (original.getSituacao() == SituacaoLancamentoContabil.ESTORNADO) {
            LancamentoContabil estorno = original.getEstornadoPorId() == null ? original
                    : lancamentoRepository.findById(original.getEstornadoPorId()).orElse(original);
            return new ResultadoContabilizacao(mapper.toResponse(estorno), false);
        }
        return new ResultadoContabilizacao(
                lancamentoService.estornar(original.getId(), new EstornarLancamentoRequest(request.motivo())), true);
    }

    /** {@code criado=false}: nada novo a reverter (reenvio, ou origem já estornada por inteiro). */
    @Transactional
    public ResultadoContabilizacao ajustar(AjustarEventoRequest request) {
        LancamentoContabil original = lancamentoRepository.travarPorOrigem(
                        request.empresaId(), request.evento(), request.origemId())
                .orElseThrow(() -> new BusinessException(ContabilidadeErrorCode.LANCAMENTO_ORIGEM_NAO_CONTABILIZADA));

        if (original.getSituacao() != SituacaoLancamentoContabil.ESTORNADO) {
            var parcial = lancamentoService.estornarParcial(original, request.valorFinal(), request.motivo());
            if (parcial.isPresent()) {
                return new ResultadoContabilizacao(parcial.get(), true);
            }
        }
        return new ResultadoContabilizacao(mapper.toResponse(original), false);
    }
}
