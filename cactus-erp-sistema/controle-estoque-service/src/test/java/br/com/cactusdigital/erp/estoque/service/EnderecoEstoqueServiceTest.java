package br.com.cactusdigital.erp.estoque.service;

import br.com.cactusdigital.erp.estoque.entity.Deposito;
import br.com.cactusdigital.erp.estoque.entity.EnderecoEstoque;
import br.com.cactusdigital.erp.estoque.entity.TipoEndereco;
import br.com.cactusdigital.erp.estoque.repository.DepositoRepository;
import br.com.cactusdigital.erp.estoque.repository.EnderecoEstoqueRepository;
import br.com.cactusdigital.erp.estoque.entity.SaldoEndereco;
import br.com.cactusdigital.erp.estoque.entity.SaldoEstoque;
import br.com.cactusdigital.erp.estoque.repository.SaldoEnderecoRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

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

    @Test
    void sugereQuemJaTemOProdutoAntesDosVaziosEPulaOcupadosPorOutro() {
        var enderecos = mock(EnderecoEstoqueRepository.class);
        var saldos = mock(SaldoEnderecoRepository.class);
        var depositos = mock(DepositoRepository.class);
        var vazio = endereco(1L, TipoEndereco.PICKING);
        var comProduto = endereco(2L, TipoEndereco.PULMAO);
        var deOutro = endereco(3L, TipoEndereco.PICKING);
        var daquele = linha("1");
        daquele.setEndereco(comProduto);
        daquele.setProdutoId(9L);
        var doOutro = linha("1");
        doOutro.setEndereco(deOutro);
        doOutro.setProdutoId(8L);
        when(depositos.findById(5L)).thenReturn(Optional.of(Deposito.builder().build()));
        when(enderecos.findByDepositoIdOrderByRuaAscPredioAscNivelAscPosicaoAsc(5L))
                .thenReturn(List.of(vazio, comProduto, deOutro));
        when(saldos.findByEnderecoDepositoId(5L)).thenReturn(List.of(daquele, doOutro));

        var sugestoes = new EnderecoEstoqueService(enderecos, saldos, null, depositos).sugerir(9L, 5L);

        assertEquals(List.of(2L, 1L), sugestoes.stream().map(s -> s.enderecoId()).toList());
    }

    private static EnderecoEstoque endereco(Long id, TipoEndereco tipo) {
        var endereco = new EnderecoEstoque();
        endereco.setId(id);
        endereco.setRua("A");
        endereco.setPredio("1");
        endereco.setNivel("1");
        endereco.setPosicao(id.toString());
        endereco.setTipo(tipo);
        return endereco;
    }

    private static SaldoEndereco linha(String quantidade) {
        var linha = new SaldoEndereco();
        linha.setQuantidade(new BigDecimal(quantidade));
        return linha;
    }
}
