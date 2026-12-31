package br.com.cactusdigital.erp.producao.client;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Contabilização da produção no contabilidade-service: idempotente por (empresa, evento, origemId). */
public interface Contabilidade {

    /** Marca, no motivo devolvido, a falha passageira que o serviço reenvia sozinho. */
    String REENVIO = "será reenviado automaticamente";

    /** @return o motivo de não ter lançado, ou {@code null} se o lançamento existe. */
    String contabilizar(Evento evento);

    /** @return o motivo de não ter estornado, ou {@code null} se estornou ou não havia o que estornar. */
    String estornar(Long empresaId, String evento, Long origemId);

    record Evento(Long empresaId, String evento, Long origemId, BigDecimal valor, LocalDate dataLancamento,
            String numeroDocumento) {
    }
}
