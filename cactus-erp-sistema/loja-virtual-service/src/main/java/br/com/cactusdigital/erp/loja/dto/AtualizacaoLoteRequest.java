package br.com.cactusdigital.erp.loja.dto;

import br.com.cactusdigital.erp.common.domain.Situacao;
import jakarta.validation.constraints.NotEmpty;
import java.math.BigDecimal;
import java.util.List;

/**
 * Edição em lote do catálogo. Só os campos informados são aplicados.
 * {@code ajustePercentualPreco} aceita negativo (desconto); {@code situacao} ativa/inativa produto e variantes.
 */
public record AtualizacaoLoteRequest(
        @NotEmpty List<Long> produtoIds,
        Situacao situacao,
        BigDecimal ajustePercentualPreco,
        Long categoriaLojaId) {
}
