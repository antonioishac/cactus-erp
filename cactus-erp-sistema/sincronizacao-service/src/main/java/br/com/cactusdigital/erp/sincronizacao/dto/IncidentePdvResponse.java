package br.com.cactusdigital.erp.sincronizacao.dto;

import java.time.Instant;

/** Incidente de um terminal do PDV (protocolo {@code PDV-AAAAMMDD-XXXXXX}) como o suporte enxerga no ERP. */
public record IncidentePdvResponse(
        Long id,
        Long lojaId,
        String dispositivoId,
        String codigo,
        String dataHora,
        String nivel,
        String modulo,
        String mensagem,
        String detalhe,
        String operador,
        String caixa,
        String versao,
        Instant recebidoEm) {
}
