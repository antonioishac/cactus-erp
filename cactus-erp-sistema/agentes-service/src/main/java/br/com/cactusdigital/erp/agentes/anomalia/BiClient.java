package br.com.cactusdigital.erp.agentes.anomalia;

import br.com.cactusdigital.erp.common.client.ServiceOAuth2ClientSupport;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Leitura do faturamento diário no BI com o token do próprio agentes-service (Client Credentials). Só leitura. */
@Component
public class BiClient {

    public record Dia(LocalDate dataReferencia, BigDecimal valorLiquido) {
    }

    public record Faturamento(List<Dia> dias) {
    }

    private final RestClient http;

    @Autowired
    public BiClient(ClientRegistrationRepository registros, OAuth2AuthorizedClientService servico,
            @Value("${cactus.clients.business-intelligence-service.base-url}") String baseUrl) {
        var manager = ServiceOAuth2ClientSupport.authorizedClientManager(registros, servico);
        this.http = ServiceOAuth2ClientSupport.applyBearerToken(RestClient.builder(), manager, "business-intelligence-service")
                .baseUrl(baseUrl).build();
    }

    /** Construtor para testes. */
    public BiClient(RestClient http) {
        this.http = http;
    }

    public Faturamento faturamento(Long empresaId, LocalDate inicio, LocalDate fim) {
        return http.get().uri("/api/v1/indicadores/faturamento?dataInicio={i}&dataFim={f}&empresaId={e}", inicio, fim, empresaId)
                .retrieve().body(Faturamento.class);
    }
}
