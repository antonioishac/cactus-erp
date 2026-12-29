package br.com.cactusdigital.erp.vendas.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.vendas.entity.Vendedor;
import br.com.cactusdigital.erp.vendas.exception.VendasErrorCode;
import br.com.cactusdigital.erp.vendas.repository.VendedorRepository;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.Objects;
import java.util.Optional;
import org.mapstruct.Named;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Service;

/**
 * Alçada de desconto: o maior desconto de item só passa do limite se quem executa a transição
 * (enviar/aprovar orçamento, confirmar venda) tiver {@value #PERMISSAO}, ou se um desconto igual
 * ou maior já foi aprovado no documento. O limite é o de quem está logado, não o do vendedor
 * escolhido no documento (ver {@link #limite}).
 */
@Service
public class AlcadaDescontoService {

    static final String PERMISSAO = "VENDAS_APROVAR_DESCONTO";

    private final VendedorRepository vendedorRepository;
    private final BigDecimal descontoPadrao;

    public AlcadaDescontoService(VendedorRepository vendedorRepository,
            @Value("${cactus.vendas.alcada.desconto-padrao:10}") BigDecimal descontoPadrao) {
        this.vendedorRepository = vendedorRepository;
        this.descontoPadrao = descontoPadrao;
    }

    public record Aprovacao(BigDecimal taxa, String aprovador) {
    }

    /** @return a aprovação a registrar no documento; vazio quando não há o que aprovar. */
    public Optional<Aprovacao> validar(Vendedor vendedor, Collection<BigDecimal> taxas, BigDecimal jaAprovada) {
        BigDecimal alcada = limite(vendedor);
        BigDecimal maior = taxas.stream().filter(Objects::nonNull).max(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
        if (alcada == null || maior.compareTo(alcada) <= 0
                || (jaAprovada != null && maior.compareTo(jaAprovada) <= 0)) {
            return Optional.empty();
        }
        Authentication autenticacao = SecurityContextHolder.getContext().getAuthentication();
        if (!podeAprovar(autenticacao)) {
            throw new BusinessException(VendasErrorCode.DESCONTO_ACIMA_DA_ALCADA,
                    "Desconto de " + percentual(maior) + " acima da sua alçada (" + percentual(alcada)
                            + "): peça a aprovação de quem tem permissão");
        }
        return Optional.of(new Aprovacao(maior, autenticacao.getName()));
    }

    /**
     * Limite (%) para o usuário logado; nulo = sem limite. Com vendedor vinculado ao usuário, vale
     * a alçada dele. Sem vínculo, quem tem {@value #PERMISSAO} segue a do vendedor do documento; os
     * demais ficam com a menor entre essa e o padrão configurado.
     */
    @Named("alcadaEfetiva")
    public BigDecimal limite(Vendedor vendedorDoDocumento) {
        Authentication autenticacao = SecurityContextHolder.getContext().getAuthentication();
        if (autenticacao instanceof JwtAuthenticationToken jwt
                && jwt.getToken().getClaim("usuarioId") instanceof Number usuarioId) {
            Optional<Vendedor> proprio = vendedorRepository.findByUsuarioId(usuarioId.longValue());
            if (proprio.isPresent()) {
                return proprio.get().getAlcadaDesconto();
            }
        }
        BigDecimal doDocumento = vendedorDoDocumento.getAlcadaDesconto();
        if (podeAprovar(autenticacao)) {
            return doDocumento;
        }
        return doDocumento == null ? descontoPadrao : doDocumento.min(descontoPadrao);
    }

    private static boolean podeAprovar(Authentication autenticacao) {
        return autenticacao != null && autenticacao.getAuthorities().stream()
                .anyMatch(a -> PERMISSAO.equals(a.getAuthority()));
    }

    private static String percentual(BigDecimal valor) {
        return valor.stripTrailingZeros().toPlainString().replace('.', ',') + "%";
    }
}
