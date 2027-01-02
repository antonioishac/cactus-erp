package br.com.cactusdigital.erp.fiscal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.cactusdigital.erp.fiscal.sefaz.SimplesNacionalProperties;
import br.com.cactusdigital.erp.fiscal.sefaz.SimplesNacionalProperties.Vigencia;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SimplesNacionalIbsCbsTest {

    private static final LocalDate MARCO = LocalDate.of(2027, 3, 1);

    private static SimplesNacionalIbsCbs com(boolean habilitado, String codigo, List<Vigencia> aliquotas) {
        return new SimplesNacionalIbsCbs(new SimplesNacionalProperties(habilitado, null, false, codigo,
                Map.of("22", "02", "2202", "03"), aliquotas));
    }

    @Test
    void codigoDeAtividadeVazioDoCompose_naoDerrubaAConfiguracao() {
        var origem = new org.springframework.boot.context.properties.source.MapConfigurationPropertySource(Map.of(
                "cactus.fiscal.ibs-cbs.simples-nacional.habilitado", "false",
                "cactus.fiscal.ibs-cbs.simples-nacional.codigo-atividade", ""));
        assertThatCode(() -> new org.springframework.boot.context.properties.bind.Binder(origem)
                .bind("cactus.fiscal.ibs-cbs.simples-nacional", SimplesNacionalProperties.class)).doesNotThrowAnyException();
    }

    @Test
    void soValeLigado_paraCrt1e2_aPartirDe01032027() {
        SimplesNacionalIbsCbs sn = com(true, "01", List.of());
        assertThat(sn.ativo("1", MARCO)).isTrue();
        assertThat(sn.ativo("2", MARCO)).isTrue();
        assertThat(sn.ativo("1", MARCO.minusDays(1))).isFalse();
        assertThat(sn.ativo("3", MARCO)).isFalse();
        assertThat(sn.ativo("4", MARCO)).isFalse();
        assertThat(com(false, "01", List.of()).ativo("1", MARCO)).isFalse();
        assertThatCode(() -> com(false, null, List.of()).verificar("1", MARCO, List.of("22021000"))).doesNotThrowAnyException();
    }

    @Test
    void semAliquotaOuCodigoRecusa_nuncaInventa() {
        assertThatThrownBy(() -> com(true, "01", List.of()).verificar("1", MARCO, List.of("10063021")))
                .hasMessageContaining("alíquotas efetivas vigentes");
        assertThatThrownBy(() -> com(true, null, List.of()).verificar("1", MARCO, List.of("10063021")))
                .hasMessageContaining("cAtivSN");
        Vigencia soCbs = new Vigencia(MARCO, null, BigDecimal.ONE);
        assertThatThrownBy(() -> com(true, "01", List.of(soCbs)).verificar("1", MARCO, List.of("10063021")))
                .hasMessageContaining("IBS");
        assertThatCode(() -> com(true, "01", List.of(soCbs)).verificar("2", MARCO, List.of("10063021"))).doesNotThrowAnyException();
    }

    @Test
    void codigoDeAtividadeUsaOPrefixoDeNcmMaisLongo() {
        SimplesNacionalIbsCbs sn = com(true, "01", List.of());
        assertThat(sn.codigoAtividade("22021000")).isEqualTo("03");
        assertThat(sn.codigoAtividade("22030000")).isEqualTo("02");
        assertThat(sn.codigoAtividade("10063021")).isEqualTo("01");
    }
}
