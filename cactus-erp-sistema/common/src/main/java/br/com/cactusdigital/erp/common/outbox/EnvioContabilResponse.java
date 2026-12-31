package br.com.cactusdigital.erp.common.outbox;

import java.time.Instant;

public record EnvioContabilResponse(Long id, OperacaoContabil operacao, Long empresaId, String evento, Long origemId,
        SituacaoEnvio situacao, int tentativas, Instant proximaTentativa, String ultimoErro, Instant criadoEm,
        Instant enviadoEm) {
}
