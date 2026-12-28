package br.com.cactusdigital.erp.vendas.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.vendas.entity.Vendedor;
import br.com.cactusdigital.erp.vendas.exception.VendasErrorCode;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.Objects;
import java.util.Optional;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

/**
 * Alçada de desconto do vendedor: o maior desconto de item só passa do limite se quem executa a
 * transição (enviar/aprovar orçamento, confirmar venda) tiver {@value #PERMISSAO}, ou se um
 * desconto igual ou maior já foi aprovado no documento. Vendedor sem alçada não tem limite.
 */
@Service
public class AlcadaDescontoService {

    static final String PERMISSAO = "VENDAS_APROVAR_DESCONTO";

    public record Aprovacao(BigDecimal taxa, String aprovador) {
    }

    /** @return a aprovação a registrar no documento; vazio quando não há o que aprovar. */
    public Optional<Aprovacao> validar(Vendedor vendedor, Collection<BigDecimal> taxas, BigDecimal jaAprovada) {
        BigDecimal alcada = vendedor.getAlcadaDesconto();
        BigDecimal maior = taxas.stream().filter(Objects::nonNull).max(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
        if (alcada == null || maior.compareTo(alcada) <= 0
                || (jaAprovada != null && maior.compareTo(jaAprovada) <= 0)) {
            return Optional.empty();
        }
        Authentication autenticacao = SecurityContextHolder.getContext().getAuthentication();
        boolean podeAprovar = autenticacao != null && autenticacao.getAuthorities().stream()
                .anyMatch(a -> PERMISSAO.equals(a.getAuthority()));
        if (!podeAprovar) {
            throw new BusinessException(VendasErrorCode.DESCONTO_ACIMA_DA_ALCADA,
                    "Desconto de " + percentual(maior) + " acima da alçada do vendedor (" + percentual(alcada)
                            + "): peça a aprovação de quem tem permissão");
        }
        return Optional.of(new Aprovacao(maior, autenticacao.getName()));
    }

    private static String percentual(BigDecimal valor) {
        return valor.stripTrailingZeros().toPlainString().replace('.', ',') + "%";
    }
}
