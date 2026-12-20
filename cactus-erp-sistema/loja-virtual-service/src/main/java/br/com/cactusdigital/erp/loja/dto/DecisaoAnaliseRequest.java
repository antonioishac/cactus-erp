package br.com.cactusdigital.erp.loja.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Decisão do lojista sobre um pagamento retido pelo antifraude (EM_ANALISE). */
public record DecisaoAnaliseRequest(@NotNull Boolean aprovar, @Size(max = 200) String motivo) {
}
