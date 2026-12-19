package br.com.cactusdigital.erp.agentes.caixa;

import br.com.cactusdigital.erp.common.client.ServiceOAuth2ClientSupport;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Leitura do financeiro (posição de caixa e fluxo projetado) com o token do agentes-service. Só leitura. */
@Component
public class FinanceiroClient {

    public record PosicaoCaixa(BigDecimal saldoGeral) {
    }

    public record PeriodoFluxo(LocalDate periodo, BigDecimal totalEntradas, BigDecimal totalSaidas, BigDecimal saldoPeriodo,
            BigDecimal saldoAcumulado) {
    }

    private final RestClient http;

    @Autowired
    public FinanceiroClient(ClientRegistrationRepository registros, OAuth2AuthorizedClientService servico,
            @Value("${cactus.clients.financeiro-service.base-url}") String baseUrl) {
        var manager = ServiceOAuth2ClientSupport.authorizedClientManager(registros, servico);
        this.http = ServiceOAuth2ClientSupport.applyBearerToken(RestClient.builder(), manager, "financeiro-service")
                .baseUrl(baseUrl).build();
    }

    /** Construtor para testes. */
    public FinanceiroClient(RestClient http) {
        this.http = http;
    }

    public PosicaoCaixa posicaoCaixa(Long empresaId) {
        return http.get().uri("/api/v1/tesouraria/posicao-caixa?empresaId={e}", empresaId).retrieve().body(PosicaoCaixa.class);
    }

    public List<PeriodoFluxo> fluxoDiario(Long empresaId, LocalDate inicio, LocalDate fim) {
        return http.get().uri("/api/v1/relatorios/fluxo-caixa?empresaId={e}&dataInicio={i}&dataFim={f}&agrupamento=DIA", empresaId, inicio, fim)
                .retrieve().body(new ParameterizedTypeReference<List<PeriodoFluxo>>() { });
    }
}
