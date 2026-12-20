package br.com.cactusdigital.erp.loja.gateway;

import br.com.cactusdigital.erp.common.exception.NotFoundException;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Catálogo dos gateways disponíveis e qual está ativo ({@code cactus.loja.pagamento.gateway}, padrão SIMULADOR). */
@Component
public class GatewaysPagamento {

    private final Map<String, GatewayPagamento> porNome;
    private final String ativo;

    public GatewaysPagamento(List<GatewayPagamento> gateways, @Value("${cactus.loja.pagamento.gateway:SIMULADOR}") String ativo) {
        this.porNome = gateways.stream().collect(Collectors.toMap(GatewayPagamento::nome, Function.identity()));
        this.ativo = ativo;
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
