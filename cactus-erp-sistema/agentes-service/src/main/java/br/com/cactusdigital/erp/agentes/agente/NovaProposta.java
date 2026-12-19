package br.com.cactusdigital.erp.agentes.agente;

import java.math.BigDecimal;

/**
 * Proposta ainda não persistida. {@code anexo} (opcional) é um arquivo gerado, mostrado como pré-visualização e
 * enviado ao serviço de destino só na aprovação.
 */
public record NovaProposta(
        String tipo,
        String referenciaTipo,
        Long referenciaId,
        String titulo,
        String descricao,
        String payloadJson,
        String evidenciaJson,
        BigDecimal confianca,
        Anexo anexo) {

    public record Anexo(String contentType, byte[] conteudo) {
    }
}
