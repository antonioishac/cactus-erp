package br.com.cactusdigital.erp.estoque.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class PontoReposicaoServiceTest {

    private static BigDecimal n(int v) {
        return BigDecimal.valueOf(v);
    }

    @Test
    void naoPrometeAMesmaSobraDuasVezes() {
        var sugestoes = PontoReposicaoService.distribuir(
                java.util.List.of(falta(1, 10), falta(2, 10)),
                java.util.List.of(new PontoReposicaoService.Sobra(7L, 2L, 30L, "B", n(4)),
                        new PontoReposicaoService.Sobra(7L, 3L, 40L, "C", n(8))));
        assertThat(sugestoes).extracting(s -> s.depositoId() + ":" + s.origemDepositoId() + ":" + s.quantidade())
                .containsExactly("1:40:8", "1:30:2", "2:30:2");
    }

    private static br.com.cactusdigital.erp.estoque.dto.ReposicaoDepositoResponse falta(long deposito, int quantidade) {
        return new br.com.cactusdigital.erp.estoque.dto.ReposicaoDepositoResponse(7L, null, deposito, "A", n(0),
                null, n(quantidade), null, n(quantidade));
    }

    @Test
    void sugereAteOMaximoOuAteOPonto() {
        assertThat(PontoReposicaoService.sugerir(n(3), n(5), n(20))).isEqualByComparingTo(n(17));
        assertThat(PontoReposicaoService.sugerir(n(3), n(5), null)).isEqualByComparingTo(n(2));
        assertThat(PontoReposicaoService.sugerir(n(6), n(5), n(20))).isNull();
        assertThat(PontoReposicaoService.sugerir(n(5), n(5), null)).isNull();
        assertThat(PontoReposicaoService.sugerir(n(0), null, n(20))).isNull();
    }
}
