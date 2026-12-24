package br.com.cactusdigital.erp.producao.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class ConversorUnidadeTest {

    private final ConversorUnidade conversor = new ConversorUnidade();

    @Test
    void converteUnidadesDaMesmaGrandeza() {
        assertThat(conversor.fator("g", "KG", null)).isEqualByComparingTo("0.001");
        assertThat(conversor.fator("L", "ML", null)).isEqualByComparingTo("1000");
        assertThat(conversor.fator("UN", "un", null)).isEqualByComparingTo("1");
    }

    @Test
    void exigeFatorQuandoNaoHaConversaoPadraoERecusaFatorContraditorio() {
        assertThatThrownBy(() -> conversor.fator("CX", "UN", null)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> conversor.fator("KG", "L", null)).isInstanceOf(BusinessException.class);
        assertThat(conversor.fator("CX", "UN", new BigDecimal("12"))).isEqualByComparingTo("12");
        assertThatThrownBy(() -> conversor.fator("G", "KG", BigDecimal.ONE)).isInstanceOf(BusinessException.class);
    }
}
