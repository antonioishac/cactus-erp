package br.com.cactusdigital.erp.financeiro.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CobrancaServiceTest {

    @Test
    void etapaMudaNos8_16e31Dias() {
        assertThat(CobrancaService.inicioDaEtapa(1)).isEqualTo(1);
        assertThat(CobrancaService.inicioDaEtapa(7)).isEqualTo(1);
        assertThat(CobrancaService.inicioDaEtapa(8)).isEqualTo(8);
        assertThat(CobrancaService.inicioDaEtapa(15)).isEqualTo(8);
        assertThat(CobrancaService.inicioDaEtapa(16)).isEqualTo(16);
        assertThat(CobrancaService.inicioDaEtapa(30)).isEqualTo(16);
        assertThat(CobrancaService.inicioDaEtapa(31)).isEqualTo(31);
    }
}
