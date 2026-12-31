package br.com.cactusdigital.erp.producao.service;

import br.com.cactusdigital.erp.common.agendamento.TarefaUnica;
import br.com.cactusdigital.erp.producao.entity.SituacaoApontamento;
import br.com.cactusdigital.erp.producao.repository.ApontamentoRepository;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Reenvia a contabilização que não chegou (contabilidade fora do ar ou queda entre o commit e o envio). */
@Slf4j
@Component
@RequiredArgsConstructor
public class ReenvioContabil {

    private final ApontamentoRepository repository;
    private final ApontamentoService apontamentos;

    @Scheduled(fixedDelayString = "${cactus.producao.contabil.reenvio-ms:60000}",
            initialDelayString = "${cactus.producao.contabil.reenvio-ms:60000}")
    @TarefaUnica("reenvio-contabil")
    public void reenviar() {
        List<Object[]> pendentes = repository.comReenvioContabil(Instant.now(),
                List.of(SituacaoApontamento.CONCLUIDO, SituacaoApontamento.ESTORNADO), PageRequest.of(0, 50));
        for (Object[] p : pendentes) {
            try {
                apontamentos.contabilizar((Long) p[0], (Long) p[1]);
            } catch (RuntimeException e) {
                log.warn("Reenvio contábil do apontamento {} falhou: {}", p[1], e.toString());
            }
        }
    }
}
