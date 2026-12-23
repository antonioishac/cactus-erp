package br.com.cactusdigital.erp.fiscal.dto;

/**
 * Orientação amigável para um cStat da SEFAZ. Não substitui o cStat/xMotivo originais gravados na nota: é só ajuda para o
 * usuário saber o que fazer.
 *
 * @param descricaoOficial descrição do Manual de Orientação do Contribuinte; {@code null} quando o código não consta
 *                         do catálogo com texto oficial seguro (não se inventa descrição)
 * @param categoria        {@code SUCESSO}, {@code CORRIGIR_DADOS}, {@code AGUARDAR}, {@code CONTINGENCIA} ou {@code DEFINITIVA}
 * @param reprocessavel    se reenviar a mesma nota depois de corrigir/aguardar pode dar certo
 */
public record OrientacaoSefaz(
        String codigo,
        String descricaoOficial,
        String categoria,
        String mensagemAmigavel,
        String acaoSugerida,
        boolean reprocessavel) {
}
