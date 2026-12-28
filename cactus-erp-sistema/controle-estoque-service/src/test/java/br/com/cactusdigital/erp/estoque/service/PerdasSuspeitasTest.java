package br.com.cactusdigital.erp.estoque.service;

import static br.com.cactusdigital.erp.estoque.entity.DirecaoAjuste.ACRESCIMO;
import static br.com.cactusdigital.erp.estoque.entity.DirecaoAjuste.DECRESCIMO;
import static br.com.cactusdigital.erp.estoque.entity.TipoMovimentoEstoque.AJUSTE;
import static br.com.cactusdigital.erp.estoque.entity.TipoMovimentoEstoque.PERDA;
import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class PerdasSuspeitasTest {

    private static Object[] linha(long produto, Object tipo, Object direcao, int quantidade) {
        return new Object[] {produto, 1L, "Loja", tipo, direcao, BigDecimal.valueOf(quantidade), BigDecimal.TEN,
                Instant.parse("2026-12-01T13:00:00Z")};
    }

    @Test
    void faltaRecorrenteApareceLiquidaDasSobras() {
        var resultado = PerdasSuspeitas.analisar(List.of(
                linha(1, PERDA, null, 3), linha(1, AJUSTE, DECRESCIMO, 2), linha(1, AJUSTE, ACRESCIMO, 1),
                linha(2, AJUSTE, DECRESCIMO, 5), linha(2, AJUSTE, DECRESCIMO, 5), linha(2, AJUSTE, ACRESCIMO, 10)), 2);

        assertThat(resultado).filteredOn(r -> r.dimensao().equals("PRODUTO")).singleElement().satisfies(r -> {
            assertThat(r.produtoId()).isEqualTo(1L);
            assertThat(r.quantidade()).isEqualByComparingTo("4");
            assertThat(r.valor()).isEqualByComparingTo("40");
        });
        assertThat(resultado).filteredOn(r -> r.dimensao().equals("TURNO")).singleElement()
                .satisfies(r -> assertThat(r.chave()).startsWith("Manhã"));
        assertThat(resultado).filteredOn(r -> r.dimensao().equals("DEPOSITO")).singleElement()
                .satisfies(r -> assertThat(r.ocorrencias()).isEqualTo(4));
    }

    @Test
    void abaixoDoMinimoNaoAparece() {
        assertThat(PerdasSuspeitas.analisar(java.util.Collections.singletonList(linha(1, PERDA, null, 3)), 2)).isEmpty();
    }
}
