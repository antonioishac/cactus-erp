package br.com.cactusdigital.erp.loja.gateway;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class GatewaysPagamentoPerfilTest {

    private static GatewaysPagamento com(String gateway, String... perfis) {
        MockEnvironment ambiente = new MockEnvironment();
        ambiente.setActiveProfiles(perfis);
        return new GatewaysPagamento(List.of(), gateway, ambiente);
    }

    @Test
    void simuladorForaDeDevETestNaoSobe() {
        assertThatThrownBy(() -> com("SIMULADOR", "prod").recusarSimuladorForaDeDesenvolvimento()).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> com("SIMULADOR").recusarSimuladorForaDeDesenvolvimento()).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> com("simulador", "homolog").recusarSimuladorForaDeDesenvolvimento()).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void simuladorEmDevOuTestEGatewayRealEmQualquerLugarSobem() {
        assertThatCode(() -> {
            com("SIMULADOR", "dev").recusarSimuladorForaDeDesenvolvimento();
            com("SIMULADOR", "test").recusarSimuladorForaDeDesenvolvimento();
            com("MERCADO_PAGO", "prod").recusarSimuladorForaDeDesenvolvimento();
        }).doesNotThrowAnyException();
    }
}
