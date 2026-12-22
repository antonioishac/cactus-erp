package br.com.cactusdigital.erp.loja.gateway;

import br.com.cactusdigital.erp.common.exception.NotFoundException;
import jakarta.annotation.PostConstruct;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

/**
 * Catálogo dos gateways disponíveis e qual está ativo ({@code cactus.loja.pagamento.gateway}, padrão SIMULADOR). O
 * simulador aprova qualquer cobrança: só sobe com o profile {@code dev} ou {@code test}; em qualquer outro ambiente o
 * serviço recusa iniciar até configurar um gateway real.
 */
@Component
public class GatewaysPagamento {

    private final Map<String, GatewayPagamento> porNome;
    private final String ativo;
    private final Environment ambiente;

    public GatewaysPagamento(List<GatewayPagamento> gateways, @Value("${cactus.loja.pagamento.gateway:SIMULADOR}") String ativo,
            Environment ambiente) {
        this.ambiente = ambiente;
        this.porNome = gateways.stream().collect(Collectors.toMap(GatewayPagamento::nome, Function.identity()));
        this.ativo = ativo;
    }

    @PostConstruct
    void recusarSimuladorForaDeDesenvolvimento() {
        if (SimuladorGatewayPagamento.NOME.equalsIgnoreCase(ativo) && !ambiente.acceptsProfiles(Profiles.of("dev", "test"))) {
            throw new IllegalStateException("O gateway de pagamento SIMULADOR só pode estar ativo nos profiles dev ou test. "
                    + "Defina cactus.loja.pagamento.gateway (CACTUS_LOJA_PAGAMENTO_GATEWAY) com um gateway real.");
        }
    }

    public GatewayPagamento ativo() {
        return por(ativo);
    }

    public GatewayPagamento por(String nome) {
        GatewayPagamento gateway = porNome.get(nome);
        if (gateway == null) {
            throw NotFoundException.of("Gateway de pagamento", nome);
        }
        return gateway;
    }
}
