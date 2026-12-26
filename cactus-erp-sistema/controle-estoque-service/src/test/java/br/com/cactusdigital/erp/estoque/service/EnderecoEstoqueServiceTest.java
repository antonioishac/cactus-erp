package br.com.cactusdigital.erp.estoque.service;

import br.com.cactusdigital.erp.estoque.entity.Deposito;
import br.com.cactusdigital.erp.estoque.entity.SaldoEndereco;
import br.com.cactusdigital.erp.estoque.entity.SaldoEstoque;
import br.com.cactusdigital.erp.estoque.repository.SaldoEnderecoRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EnderecoEstoqueServiceTest {

    @Test
    void baixaTiraDosEnderecosSoOQuePassaDoFisico() {
        var repo = mock(SaldoEnderecoRepository.class);
        var primeiro = linha("3");
        var segundo = linha("5");
        var deposito = Deposito.builder().build();
        deposito.setId(2L);
        when(repo.travarDoProduto(1L, 2L)).thenReturn(List.of(primeiro, segundo));

        new EnderecoEstoqueService(null, repo, null, null).ajustarAoSaldo(
                SaldoEstoque.builder().produtoId(1L).deposito(deposito).quantidade(new BigDecimal("4")).build());

        verify(repo).delete(primeiro);
        assertEquals(new BigDecimal("4"), segundo.getQuantidade());
    }

    private static SaldoEndereco linha(String quantidade) {
        var linha = new SaldoEndereco();
        linha.setQuantidade(new BigDecimal(quantidade));
        return linha;
    }
}
