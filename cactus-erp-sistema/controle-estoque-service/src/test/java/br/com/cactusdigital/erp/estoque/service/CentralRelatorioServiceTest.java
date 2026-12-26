package br.com.cactusdigital.erp.estoque.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cactusdigital.erp.estoque.entity.EstoqueMovimento;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class CentralRelatorioServiceTest {

    @Test
    void refazMediaPonderadaPelosMovimentos() {
        CentralRelatorioService.Posicao posicao = new CentralRelatorioService.Posicao();
        posicao.aplicar(movimento("0", "10", "2"));
        posicao.aplicar(movimento("10", "20", "4"));
        assertThat(posicao.valorFifo()).isEqualByComparingTo("60");
        posicao.aplicar(movimento("20", "5", "3"));

        assertThat(posicao.quantidade).isEqualByComparingTo("5");
        assertThat(posicao.custoMedio).isEqualByComparingTo("3");
    }

    private static EstoqueMovimento movimento(String anterior, String novo, String custo) {
        EstoqueMovimento m = new EstoqueMovimento();
        m.setQuantidadeAnterior(new BigDecimal(anterior));
        m.setQuantidadeNova(new BigDecimal(novo));
        m.setCustoUnitario(new BigDecimal(custo));
        return m;
    }
}
