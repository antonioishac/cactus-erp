package br.com.cactuserp.pdv.config;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.context.support.GenericApplicationContext;

class GuardaSchemaTesteTest {

    @Test
    void barraSchemaRealEOutrasUrls() {
        for (String url : new String[] {"jdbc:mysql://localhost:3306/cactus_pdv", "jdbc:mysql://localhost:3306/cactus_pdv?useSSL=false",
                "jdbc:mysql://localhost:3306/cactus_pdv_e2e_x", "jdbc:mysql://localhost:3306/cactus_erp", "jdbc:mysql://h/x?c=/cactus_pdv_e2e", "", null}) {
            assertThatThrownBy(() -> GuardaSchemaTeste.validar(url)).as(String.valueOf(url)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("TRAVA DE TESTE");
        }
    }

    @Test
    void liberaE2eH2ETestcontainers() {
        for (String url : new String[] {"jdbc:mysql://localhost:3306/cactus_pdv_e2e", "jdbc:mysql://127.0.0.1/cactus_pdv_e2e?useSSL=false",
                "jdbc:h2:mem:t", "jdbc:tc:mysql:8:///cactus_pdv_e2e"}) {
            assertThatCode(() -> GuardaSchemaTeste.validar(url)).as(url).doesNotThrowAnyException();
        }
    }

    @Test
    void initializerLeAUrlDoAmbiente() {
        var ctx = new GenericApplicationContext();
        ctx.setEnvironment(new MockEnvironment().withProperty("spring.datasource.url", "jdbc:mysql://localhost:3306/cactus_pdv"));
        assertThatThrownBy(() -> new GuardaSchemaTeste().initialize(ctx)).isInstanceOf(IllegalStateException.class);
    }
}
