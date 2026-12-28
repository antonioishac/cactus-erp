package br.com.cactusdigital.erp.estoque.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cactusdigital.erp.estoque.entity.EstoqueMovimento;
import br.com.cactusdigital.erp.estoque.entity.Lote;
import br.com.cactusdigital.erp.estoque.entity.OrigemMovimentoEstoque;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class RastreioLoteServiceTest {

    @Test
    void consumoLiquidoPorOrdemProdutoELote() {
        Lote lote = Lote.builder().id(7L).codigo("A1").build();
        var consumos = List.of(movimento(1L, lote, OrigemMovimentoEstoque.PRODUCAO_CONSUMO, "5"),
                movimento(1L, lote, OrigemMovimentoEstoque.PRODUCAO_CONSUMO, "3"),
                movimento(1L, lote, OrigemMovimentoEstoque.ESTORNO_PRODUCAO_CONSUMO, "3"),
                movimento(2L, null, OrigemMovimentoEstoque.PRODUCAO_CONSUMO, "2"),
                movimento(2L, null, OrigemMovimentoEstoque.ESTORNO_PRODUCAO_CONSUMO, "2"));

        assertThat(RastreioLoteService.insumos(consumos)).singleElement().satisfies(i -> {
            assertThat(i.loteCodigo()).isEqualTo("A1");
            assertThat(i.quantidade()).isEqualByComparingTo("5");
        });
    }

    private static EstoqueMovimento movimento(Long produtoId, Lote lote, OrigemMovimentoEstoque origem, String qtd) {
        return EstoqueMovimento.builder().produtoId(produtoId).lote(lote).origemTipo(origem)
                .quantidade(new BigDecimal(qtd)).observacao("Ordem de produção 1").build();
    }
}
