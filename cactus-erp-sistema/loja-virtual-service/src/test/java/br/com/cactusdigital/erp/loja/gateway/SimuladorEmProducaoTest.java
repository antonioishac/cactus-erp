package br.com.cactusdigital.erp.loja.gateway;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.util.ReflectionTestUtils;

class SimuladorEmProducaoTest {

    private static SimuladorGatewayPagamento simulador(String perfil, String segredo) {
        MockEnvironment ambiente = new MockEnvironment();
        ambiente.setActiveProfiles(perfil);
        SimuladorGatewayPagamento gateway = new SimuladorGatewayPagamento(null, ambiente);
        ReflectionTestUtils.setField(gateway, "segredo", segredo);
        return gateway;
    }

    @Test
    void producaoRecusaOSegredoDoRepositorio() {
        assertThatThrownBy(() -> simulador("prod", SimuladorGatewayPagamento.SEGREDO_DEV)
                .recusarSegredoDeDesenvolvimentoEmProducao()).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void semProfileDeDesenvolvimentoTambemRecusaOSegredoDoRepositorio() {
        assertThatThrownBy(() -> simulador("homolog", SimuladorGatewayPagamento.SEGREDO_DEV)
                .recusarSegredoDeDesenvolvimentoEmProducao()).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> simulador("prod", "curto").recusarSegredoDeDesenvolvimentoEmProducao())
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void desenvolvimentoSegueComOPadraoEProducaoAceitaSegredoProprio() {
        assertThatCode(() -> {
            simulador("dev", SimuladorGatewayPagamento.SEGREDO_DEV).recusarSegredoDeDesenvolvimentoEmProducao();
            simulador("prod", "um-segredo-proprio-bem-comprido").recusarSegredoDeDesenvolvimentoEmProducao();
        }).doesNotThrowAnyException();
    }
}
