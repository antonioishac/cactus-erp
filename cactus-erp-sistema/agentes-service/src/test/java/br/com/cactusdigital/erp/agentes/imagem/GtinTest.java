package br.com.cactusdigital.erp.agentes.imagem;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class GtinTest {

    @Test
    void aceitaGtinComDigitoVerificadorCerto() {
        assertThat(Gtin.valido("7891000100103")).isTrue(); // EAN-13
        assertThat(Gtin.valido("96385074")).isTrue();      // EAN-8
        assertThat(Gtin.valido(" 7891000100103 ")).isTrue();
    }

    @Test
    void recusaDigitoErradoTamanhoErradoELixo() {
        assertThat(Gtin.valido("7891000100104")).isFalse();
        assertThat(Gtin.valido("123")).isFalse();
        assertThat(Gtin.valido("0000000000000")).isFalse();
        assertThat(Gtin.valido("789100010010A")).isFalse();
        assertThat(Gtin.valido(null)).isFalse();
        assertThat(Gtin.valido("")).isFalse();
    }
}
