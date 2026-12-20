package br.com.cactusdigital.erp.loja.gateway;

import br.com.cactusdigital.erp.loja.entity.FormaPagamentoLoja;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * O que o gateway precisa para cobrar. O cartão chega só como token (nunca o número); {@code expiraEm} vale para PIX
 * e boleto (vencimento).
 */
public record SolicitacaoCobranca(
        Long pedidoId,
        FormaPagamentoLoja forma,
        BigDecimal valor,
        int parcelas,
        String cartaoToken,
        String cartaoBandeira,
        String cartaoFinal,
        Instant expiraEm,
        String nomeLoja,
        String emailComprador) {
}
