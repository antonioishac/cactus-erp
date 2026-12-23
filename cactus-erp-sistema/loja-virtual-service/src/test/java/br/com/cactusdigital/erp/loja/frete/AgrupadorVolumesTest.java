package br.com.cactusdigital.erp.loja.frete;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class AgrupadorVolumesTest {

    private static ItemFrete item(String peso, String c, String l, String a, String qtd, String valor) {
        return new ItemFrete(new BigDecimal(peso), new BigDecimal(c), new BigDecimal(l), new BigDecimal(a), new BigDecimal(qtd), new BigDecimal(valor));
    }

    @Test
    void unidadesDaMesmaLinhaEmpilhamNaAltura() {
        List<VolumeFrete> v = AgrupadorVolumes.agrupar(List.of(item("0.5", "20", "15", "10", "3", "90")));

        assertThat(v).hasSize(1);
        assertThat(v.get(0).pesoKg()).isEqualByComparingTo("1.5");
        assertThat(v.get(0).comprimentoCm()).isEqualTo(20);
        assertThat(v.get(0).larguraCm()).isEqualTo(15);
        assertThat(v.get(0).alturaCm()).isEqualTo(30);
        assertThat(v.get(0).valorDeclarado()).isEqualByComparingTo("90");
    }

    @Test
    void linhasDiferentesSomamVolumeComBaseMaxima() {
        // A: 20x10x5 (1000 cm³); B: 10x30x4 (1200 cm³) -> base 20x30 = 600, altura = max(5, 4, 2200/600 = 3,67) = 5
        List<VolumeFrete> v = AgrupadorVolumes.agrupar(List.of(
                item("1", "20", "10", "5", "1", "10"), item("2", "10", "30", "4", "1", "20")));

        assertThat(v).hasSize(1);
        assertThat(v.get(0).pesoKg()).isEqualByComparingTo("3");
        assertThat(v.get(0).comprimentoCm()).isEqualTo(20);
        assertThat(v.get(0).larguraCm()).isEqualTo(30);
        assertThat(v.get(0).alturaCm()).isEqualTo(5);
        assertThat(v.get(0).valorDeclarado()).isEqualByComparingTo("30");
    }

    @Test
    void pesoCubadoPrevaleceQuandoMaiorQueOReal() {
        VolumeFrete v = new VolumeFrete(new BigDecimal("1"), 60, 40, 30, BigDecimal.TEN); // 72000/6000 = 12 kg
        assertThat(v.pesoCubadoKg()).isEqualByComparingTo("12");
        assertThat(v.pesoCobravelKg()).isEqualByComparingTo("12");
        assertThat(new VolumeFrete(new BigDecimal("5"), 10, 10, 10, BigDecimal.TEN).pesoCobravelKg()).isEqualByComparingTo("5");
    }

    @Test
    void passandoDoLimiteDeTrintaQuilosAbreNovoVolume() {
        List<VolumeFrete> v = AgrupadorVolumes.agrupar(List.of(
                item("20", "30", "30", "30", "1", "100"), item("15", "30", "30", "30", "1", "50")));

        assertThat(v).hasSize(2);
        assertThat(v.get(0).pesoKg()).isEqualByComparingTo("20");
        assertThat(v.get(1).pesoKg()).isEqualByComparingTo("15");
    }

    @Test
    void linhaMaisPesadaQueOLimiteViraVolumesIguais() {
        List<VolumeFrete> v = AgrupadorVolumes.agrupar(List.of(item("25", "40", "40", "40", "2", "200"))); // 50 kg

        assertThat(v).hasSize(2);
        assertThat(v.get(0).pesoKg()).isEqualByComparingTo("25");
        assertThat(v.get(0).valorDeclarado()).isEqualByComparingTo("100");
        assertThat(v.get(0).alturaCm()).isEqualTo(40);
    }
}
