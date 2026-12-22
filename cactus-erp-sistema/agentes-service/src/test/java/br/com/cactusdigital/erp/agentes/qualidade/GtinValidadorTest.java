package br.com.cactusdigital.erp.agentes.qualidade;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class GtinValidadorTest {

    @Test
    void aceitaGtinsComDigitoVerificadorCorreto() {
        assertThat(GtinValidador.valido("7891000100103")).isTrue();
        assertThat(GtinValidador.valido("4006381333931")).isTrue();
        assertThat(GtinValidador.valido("96385074")).isTrue(); // EAN-8
        assertThat(GtinValidador.valido("036000291452")).isTrue(); // UPC-A (12)
    }

    @Test
    void recusaDigitoErradoTamanhoErradoELetras() {
        assertThat(GtinValidador.valido("7891000100104")).isFalse();
        assertThat(GtinValidador.valido("789100010010")).isFalse();
        assertThat(GtinValidador.valido("789-1000100103")).isFalse();
        assertThat(GtinValidador.valido("SEM GTIN")).isFalse();
        assertThat(GtinValidador.valido("")).isFalse();
        assertThat(GtinValidador.valido(null)).isFalse();
    }

    @Test
    void limparTiraSeparadores() {
        assertThat(GtinValidador.limpar("789 1000.1001-03")).isEqualTo("7891000100103");
        assertThat(GtinValidador.digitoVerificador("789100010010")).isEqualTo(3);
    }
}
