package br.com.cactusdigital.erp.vendas.client;

/** Espelho de {@code contabilidade-service.EstornarEventoRequest}; {@code evento} viaja como texto. */
public record EstornarEventoClientRequest(
        Long empresaId,
        String evento,
        Long origemId,
        String motivo) {
}
