package br.com.cactusdigital.erp.compras.service;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import br.com.cactusdigital.erp.common.saga.SagaAuditor;
import br.com.cactusdigital.erp.compras.entity.SituacaoPassoSaga;

/**
 * Persiste a trilha de uma saga de compras em {@code SagaExecucao} (via {@link SagaAuditoriaService},
 * {@code REQUIRES_NEW}). Não é bean: uma instância por execução, pois guarda o id da execução.
 */
class CompraSagaAuditor<C extends BaseEntity> implements SagaAuditor<C> {

    private final SagaAuditoriaService auditoriaService;
    private Long sagaExecucaoId;

    private final String referenciaTipo;

    CompraSagaAuditor(SagaAuditoriaService auditoriaService, String referenciaTipo) {
        this.auditoriaService = auditoriaService;
        this.referenciaTipo = referenciaTipo;
    }

    @Override
    public void aoIniciar(String sagaNome, C referencia) {
        sagaExecucaoId = auditoriaService.iniciar(sagaNome, referenciaTipo, referencia.getId());
    }

    @Override
    public void aoExecutarPasso(String sagaNome, String passoNome, C referencia) {
        auditoriaService.registrarPasso(sagaExecucaoId, passoNome, SituacaoPassoSaga.EXECUTADO, null);
    }

    @Override
    public void aoCompensarPasso(String sagaNome, String passoNome, C referencia) {
        auditoriaService.registrarPasso(sagaExecucaoId, passoNome, SituacaoPassoSaga.COMPENSADO, null);
    }

    @Override
    public void aoFalharCompensacao(String sagaNome, String passoNome, C referencia, Exception motivo) {
        auditoriaService.registrarPasso(sagaExecucaoId, passoNome, SituacaoPassoSaga.FALHOU_AO_COMPENSAR, truncar(motivo.getMessage()));
    }

    @Override
    public void aoFalhar(String sagaNome, String passoNomeQueFalhou, C referencia, RuntimeException causa, boolean compensacaoCompleta) {
        auditoriaService.finalizarComFalha(sagaExecucaoId, passoNomeQueFalhou, truncar(causa.getMessage()), compensacaoCompleta);
    }

    @Override
    public void aoConcluir(String sagaNome, C referencia) {
        auditoriaService.finalizarComSucesso(sagaExecucaoId);
    }

    /** {@code motivo_erro} é {@code VARCHAR(500)} — mesma cautela já registrada em `vendas-service.VendaSagaAuditor`. */
    private static String truncar(String texto) {
        if (texto == null) {
            return null;
        }
        return texto.length() > 500 ? texto.substring(0, 500) : texto;
    }
}
