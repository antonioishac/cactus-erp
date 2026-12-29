package br.com.cactusdigital.erp.vendas.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.vendas.entity.Vendedor;
import br.com.cactusdigital.erp.vendas.repository.VendedorRepository;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

class AlcadaDescontoServiceTest {

    private final VendedorRepository repository = mock(VendedorRepository.class);
    private final AlcadaDescontoService service = new AlcadaDescontoService(repository, new BigDecimal("10"));

    @AfterEach
    void limpar() {
        SecurityContextHolder.clearContext();
    }

    private static Vendedor comAlcada(String alcada) {
        return Vendedor.builder().alcadaDesconto(alcada == null ? null : new BigDecimal(alcada)).build();
    }

    private static List<BigDecimal> taxas(String... valores) {
        return Arrays.stream(valores).map(BigDecimal::new).toList();
    }

    private static void autenticar(String permissao) {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("gerente", "x", permissao));
    }

    @Test
    void dentroDaAlcadaOuSemAlcadaNaoPedeAprovacao() {
        assertTrue(service.validar(comAlcada("10"), taxas("10.000000", "5"), null).isEmpty());
        assertTrue(service.validar(comAlcada(null), taxas("10"), null).isEmpty());
    }

    private static void logar(long usuarioId) {
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "none").claim("usuarioId", usuarioId).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of()));
    }

    @Test
    void escolherVendedorSemAlcadaNaoContornaOPadrao() {
        assertThrows(BusinessException.class, () -> service.validar(comAlcada(null), taxas("11"), null));
        assertThrows(BusinessException.class, () -> service.validar(comAlcada("50"), taxas("11"), null));
        assertThrows(BusinessException.class, () -> service.validar(comAlcada("5"), taxas("6"), null));
    }

    @Test
    void usuarioVinculadoSegueAPropriaAlcada() {
        logar(7);
        when(repository.findByUsuarioId(7L)).thenReturn(Optional.of(comAlcada("3")));
        assertThrows(BusinessException.class, () -> service.validar(comAlcada(null), taxas("4"), null));
        when(repository.findByUsuarioId(7L)).thenReturn(Optional.of(comAlcada("20")));
        assertTrue(service.validar(comAlcada("5"), taxas("15"), null).isEmpty());
    }

    @Test
    void acimaDaAlcadaSemPermissaoRecusa() {
        autenticar("VENDAS_VENDER");
        assertThrows(BusinessException.class, () -> service.validar(comAlcada("10"), taxas("10.5"), null));
    }

    @Test
    void acimaDaAlcadaComPermissaoRegistraAprovador() {
        autenticar("VENDAS_APROVAR_DESCONTO");
        var aprovacao = service.validar(comAlcada("10"), taxas("5", "15"), null).orElseThrow();
        assertEquals(new BigDecimal("15"), aprovacao.taxa());
        assertEquals("gerente", aprovacao.aprovador());
    }

    @Test
    void aprovacaoJaDadaCobreAteATaxaAprovada() {
        autenticar("VENDAS_VENDER");
        assertTrue(service.validar(comAlcada("10"), taxas("15"), new BigDecimal("15")).isEmpty());
        assertThrows(BusinessException.class,
                () -> service.validar(comAlcada("10"), taxas("16"), new BigDecimal("15")));
    }
}
