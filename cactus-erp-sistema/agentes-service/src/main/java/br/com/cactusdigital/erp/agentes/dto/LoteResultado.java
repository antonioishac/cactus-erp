package br.com.cactusdigital.erp.agentes.dto;

import java.util.List;

public record LoteResultado(int aplicadas, int falhas, List<PropostaResponse> propostas) {
}
