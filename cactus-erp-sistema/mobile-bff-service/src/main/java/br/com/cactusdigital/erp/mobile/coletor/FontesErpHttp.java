package br.com.cactusdigital.erp.mobile.coletor;

import br.com.cactusdigital.erp.common.client.ServiceOAuth2ClientSupport;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
@ConditionalOnProperty(name = "cactus.mobile.coletor.habilitado", havingValue = "true")
class FontesErpHttp implements FontesErp {

    private final RestClient estoque;
    private final RestClient financeiro;
    private final RestClient fiscal;

    FontesErpHttp(ClientRegistrationRepository registros, OAuth2AuthorizedClientService clientes,
            @Value("${cactus.clients.estoque}") String estoqueUrl,
            @Value("${cactus.clients.financeiro}") String financeiroUrl,
            @Value("${cactus.clients.fiscal}") String fiscalUrl) {
        var manager = ServiceOAuth2ClientSupport.authorizedClientManager(registros, clientes);
        this.estoque = ServiceOAuth2ClientSupport.applyBearerToken(RestClient.builder(), manager, "erp").baseUrl(estoqueUrl).build();
        this.financeiro = ServiceOAuth2ClientSupport.applyBearerToken(RestClient.builder(), manager, "erp").baseUrl(financeiroUrl).build();
        this.fiscal = ServiceOAuth2ClientSupport.applyBearerToken(RestClient.builder(), manager, "erp").baseUrl(fiscalUrl).build();
    }

    private record Pagina(List<Nota> conteudo) {}

    @Override
    public List<Nota> notasRejeitadas(Long empresaId) {
        return fiscal.get()
                .uri("/api/v1/notas-fiscais?situacao=REJEITADA&empresaId={e}&size=50&sort=id,desc", empresaId)
                .retrieve().body(Pagina.class).conteudo();
    }

    @Override
    public List<Titulo> pagarAte(Long empresaId, LocalDate data) {
        return Arrays.asList(financeiro.get()
                .uri("/api/v1/relatorios/titulos-em-aberto?tipo=PAGAR&empresaId={e}&dataFim={d}", empresaId, data)
                .retrieve().body(Titulo[].class));
    }

    @Override
    public List<Reposicao> reposicao(Long empresaId) {
        return Arrays.asList(estoque.get()
                .uri("/api/v1/insights/reposicao?empresaId={e}&prazoDias=7&coberturaDias=30&limite=500", empresaId)
                .retrieve().body(Reposicao[].class));
    }
}
