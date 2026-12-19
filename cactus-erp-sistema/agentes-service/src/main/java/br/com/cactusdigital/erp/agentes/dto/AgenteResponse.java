package br.com.cactusdigital.erp.agentes.dto;

import br.com.cactusdigital.erp.agentes.entity.PerfilModelo;
import br.com.cactusdigital.erp.agentes.entity.PoliticaAgente;
import java.math.BigDecimal;

/** Um agente como a Central o mostra: catálogo + ajuste da empresa + contagem de propostas. */
public record AgenteResponse(
        String codigo, String nome, String descricao, boolean ativo, PoliticaAgente politica,
        BigDecimal confiancaMinima, PerfilModelo perfilModelo, long pendentes, long aplicadas, long rejeitadas) {
}
