package br.com.cactusdigital.erp.estoque.dto;

import jakarta.validation.constraints.Size;
import java.util.List;

/** {@code parecer} é obrigatório na reprovação; {@code aprovadorId} só acima do limite de aprovação da perda. */
public record DecisaoInspecaoRequest(@Size(max = 500) String parecer, Long aprovadorId, List<Boolean> conformidade) {
}
