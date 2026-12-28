package br.com.cactusdigital.erp.financeiro.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cactusdigital.erp.financeiro.dto.CobrancaDtos.RegistroRequest;
import br.com.cactusdigital.erp.financeiro.entity.CanalCobranca;
import jakarta.validation.Validation;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class PromessaCobrancaTest {

    @Test
    void recusaPromessaNoPassado() {
        try (var fabrica = Validation.buildDefaultValidatorFactory()) {
            var validador = fabrica.getValidator();
            assertThat(validador.validate(pedido(LocalDate.now().minusDays(1)))).hasSize(1);
            assertThat(validador.validate(pedido(LocalDate.now()))).isEmpty();
            assertThat(validador.validate(pedido(null))).isEmpty();
        }
    }

    private static RegistroRequest pedido(LocalDate promessa) {
        return new RegistroRequest(CanalCobranca.values()[0], "ligou", promessa);
    }
}
