package br.com.cactusdigital.erp.estoque.service;

import br.com.cactusdigital.erp.estoque.entity.Deposito;
import br.com.cactusdigital.erp.estoque.entity.SaldoEstoque;
import br.com.cactusdigital.erp.estoque.repository.SaldoEstoqueRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SaldoConsolidadoTest {

    @AfterEach
    void limpar() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void soEmpresasComAcessoECustoSoOndePermitido() {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("u", null, "CUSTO_CONSULTAR"));
        var repository = mock(SaldoEstoqueRepository.class);
        var empresas = mock(EmpresasDoUsuario.class);
        when(empresas.listar()).thenReturn(List.of(
                new EmpresasDoUsuario.Acesso(1L, Set.of("ESTOQUE_CONSULTAR", "CUSTO_CONSULTAR")),
                new EmpresasDoUsuario.Acesso(2L, Set.of("ESTOQUE_CONSULTAR")),
                new EmpresasDoUsuario.Acesso(3L, Set.of("VENDA_CONSULTAR"))));
        var saldos = List.of(saldo(1L), saldo(2L));
        when(repository.buscarDoProdutoNasEmpresas(9L, Set.of(1L, 2L))).thenReturn(saldos);

        var resposta = new SaldoEstoqueService(repository, null, empresas, null, null, null).consolidado(9L);

        assertThat(resposta).extracting(r -> r.custoMedioPonderado()).containsExactly(BigDecimal.TEN, null);
        assertThat(resposta.get(0).quantidadeDisponivel()).isEqualByComparingTo("7");
    }

    private static SaldoEstoque saldo(Long empresaId) {
        var deposito = new Deposito();
        deposito.setEmpresaId(empresaId);
        var saldo = new SaldoEstoque();
        saldo.setDeposito(deposito);
        saldo.setQuantidade(BigDecimal.TEN);
        saldo.setQuantidadeReservada(new BigDecimal("2"));
        saldo.setQuantidadeBloqueada(BigDecimal.ONE);
        saldo.setCustoMedioPonderado(BigDecimal.TEN);
        return saldo;
    }
}
