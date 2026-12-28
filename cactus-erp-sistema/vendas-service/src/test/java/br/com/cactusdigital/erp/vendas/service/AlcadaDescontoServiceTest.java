package br.com.cactusdigital.erp.vendas.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.vendas.entity.Vendedor;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

class AlcadaDescontoServiceTest {

    private final AlcadaDescontoService service = new AlcadaDescontoService();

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
        assertTrue(service.validar(comAlcada(null), taxas("90"), null).isEmpty());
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
