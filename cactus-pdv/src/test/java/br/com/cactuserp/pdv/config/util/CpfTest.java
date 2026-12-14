package br.com.cactuserp.pdv.config.util;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CpfTest {

    @Test
    void confereOsDigitosVerificadores() {
        assertThat(Cpf.valido("52998224725")).isTrue();
        assertThat(Cpf.valido("52998224724")).isFalse();
        assertThat(Cpf.valido("11111111111")).isFalse();
        assertThat(Cpf.valido("123")).isFalse();
        assertThat(Cpf.valido(null)).isFalse();
    }
}
