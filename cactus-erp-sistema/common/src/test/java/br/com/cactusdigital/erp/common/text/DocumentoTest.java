package br.com.cactusdigital.erp.common.text;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class DocumentoTest {

    @Test
    void validaCpf() {
        assertThat(Documento.cpfValido("52998224725")).isTrue();
        assertThat(Documento.cpfValido("52998224726")).isFalse();
        assertThat(Documento.cpfValido("11111111111")).isFalse();
        assertThat(Documento.cpfValido("123")).isFalse();
    }

    @Test
    void validaCnpjNumericoEAlfanumerico() {
        assertThat(Documento.cnpjValido("11222333000181")).isTrue();
        assertThat(Documento.cnpjValido("12ABC34501DE35")).isTrue();
        assertThat(Documento.cnpjValido("12ABC34501DE36")).isFalse();
        assertThat(Documento.cnpjValido("11111111111111")).isFalse();
        assertThat(Documento.cnpjValido("00000000000000")).isFalse();
        assertThat(Documento.normalizar("12.abc.345/01de-35")).isEqualTo("12ABC34501DE35");
    }
}
