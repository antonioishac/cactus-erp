package br.com.cactusdigital.erp.contabilidade.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.contabilidade.dto.AjustarEventoRequest;
import br.com.cactusdigital.erp.contabilidade.dto.ContabilizarEventoRequest;
import br.com.cactusdigital.erp.contabilidade.dto.EstornarEventoRequest;
import br.com.cactusdigital.erp.contabilidade.dto.ReprocessamentoResponse;
import br.com.cactusdigital.erp.contabilidade.dto.ResultadoContabilizacao;
import br.com.cactusdigital.erp.contabilidade.entity.EventoContabilPendente;
import br.com.cactusdigital.erp.contabilidade.exception.ContabilidadeErrorCode;
import java.util.List;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Entrada dos eventos de negócio: chama o motor e não deixa o fato se perder. Os serviços de origem enviam uma vez
 * só, então um evento recusado (sem regra, contas inválidas) vira pendência reprocessável, e o estorno/devolução
 * de um fato ainda pendente vale sobre a própria pendência. Sem {@code @Transactional} de propósito: a pendência é
 * gravada depois do rollback do motor.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RecepcaoEventoContabilService {

    private final ContabilizacaoService contabilizacaoService;
    private final ContabilizacaoEstornoService estornoService;
    private final EventoPendenteService pendencias;
    private final TransactionTemplate transacao;

    public ResultadoContabilizacao contabilizar(ContabilizarEventoRequest request) {
        try {
            return transacao.execute(status -> {
                Optional<EventoContabilPendente> pendente =
                        pendencias.travar(request.empresaId(), request.evento(), request.origemId());
                if (pendente.filter(EventoContabilPendente::isCancelado).isPresent()) {
                    throw new ConflictException(ContabilidadeErrorCode.LANCAMENTO_ORIGEM_JA_ESTORNADA);
                }
                ResultadoContabilizacao resultado = contabilizacaoService.contabilizar(
                        pendente.map(EventoPendenteService::evento).orElse(request));
                pendente.ifPresent(pendencias::remover);
                return resultado;
            });
        } catch (BusinessException recusa) {
            try {
                pendencias.registrar(request, recusa.getMessage());
            } catch (RuntimeException falha) {
                log.warn("Não foi possível guardar a pendência (evento={}, origemId={}): {}",
                        request.evento(), request.origemId(), falha.toString());
            }
            throw recusa;
        }
    }

    public ResultadoContabilizacao estornar(EstornarEventoRequest request) {
        return ouNaPendencia(() -> estornoService.estornar(request),
                () -> pendencias.cancelar(request.empresaId(), request.evento(), request.origemId()));
    }

    public ResultadoContabilizacao ajustar(AjustarEventoRequest request) {
        return ouNaPendencia(() -> estornoService.ajustar(request),
                () -> pendencias.reduzir(request.empresaId(), request.evento(), request.origemId(), request.valorFinal()));
    }

    public ReprocessamentoResponse reprocessarTodas(Long empresaId) {
        int contabilizados = 0;
        List<ContabilizarEventoRequest> emAberto = pendencias.emAberto(empresaId);
        for (ContabilizarEventoRequest evento : emAberto) {
            try {
                contabilizar(evento);
                contabilizados++;
            } catch (RuntimeException recusa) {
                log.info("Pendência não contabilizada (evento={}, origemId={}): {}",
                        evento.evento(), evento.origemId(), recusa.getMessage());
            }
        }
        return new ReprocessamentoResponse(contabilizados, emAberto.size() - contabilizados);
    }

    /** Sem lançamento para mexer, aplica na pendência; se ela sumiu no meio tempo (reprocessada), tenta de novo. */
    private static ResultadoContabilizacao ouNaPendencia(
            Supplier<ResultadoContabilizacao> noLancamento, BooleanSupplier naPendencia) {
        try {
            return noLancamento.get();
        } catch (BusinessException semLancamento) {
            if (semLancamento.getErrorCode() != ContabilidadeErrorCode.LANCAMENTO_ORIGEM_NAO_CONTABILIZADA
                    || naPendencia.getAsBoolean()) {
                throw semLancamento;
            }
            return noLancamento.get();
        }
    }
}
