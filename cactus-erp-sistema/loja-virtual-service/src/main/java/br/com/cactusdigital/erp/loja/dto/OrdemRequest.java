package br.com.cactusdigital.erp.loja.dto;

import jakarta.validation.constraints.NotEmpty;
import java.util.List;

/** Ids na nova ordem de exibição (o primeiro vira posição 0). Deve conter exatamente os itens existentes. */
public record OrdemRequest(@NotEmpty List<Long> ids) {
}
