package br.com.cactuserp.pdv.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cactuserp.pdv.entity.ContaAbertaItem;
import br.com.cactuserp.pdv.entity.PdvVendaCabecalho;
import br.com.cactuserp.pdv.entity.PdvVendaDetalhe;
import br.com.cactuserp.pdv.entity.Produto;
import br.com.cactuserp.pdv.entity.SimNao;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ComandaVendaServiceTest {

    private static PdvVendaDetalhe item(String nome, Long subgrupo, String quantidade) {
        Produto p = new Produto();
        p.setDescricaoPdv(nome);
        p.setProdutoSubgrupo(subgrupo);
        PdvVendaDetalhe d = new PdvVendaDetalhe();
        d.setProduto(p);
        d.setQuantidade(new BigDecimal(quantidade));
        d.setCancelado(SimNao.N);
        return d;
    }

    @Test
    void filtraSubgrupoCanceladoEItemDeContaEFormata() {
        PdvVendaDetalhe lanche = item("X-SALADA", 7L, "2.000000");
        PdvVendaDetalhe sabao = item("SABAO", 9L, "1");
        PdvVendaDetalhe cancelado = item("SUCO", 7L, "1");
        cancelado.setCancelado(SimNao.S);
        PdvVendaDetalhe daMesa = item("PIZZA", 7L, "1");
        daMesa.setContaAbertaItem(new ContaAbertaItem());
        List<PdvVendaDetalhe> todos = List.of(lanche, sabao, cancelado, daMesa);

        assertThat(ComandaVendaService.paraProducao(todos, Set.of(7L))).containsExactly(lanche);
        assertThat(ComandaVendaService.paraProducao(todos, Set.of())).containsExactly(lanche, sabao);
        assertThat(ComandaVendaService.linhas(new PdvVendaCabecalho(), List.of(lanche), LocalDateTime.of(2026, 1, 2, 12, 30)))
                .contains("02/01 12:30", "2 x X-SALADA");
    }
}
