package br.com.cactusdigital.erp.agentes.agente;

import java.util.List;

/** Saída de uma rodada: propostas novas e contadores para a auditoria. */
public record ResultadoAgente(List<NovaProposta> propostas, int itensAnalisados, String resumo) {
}
