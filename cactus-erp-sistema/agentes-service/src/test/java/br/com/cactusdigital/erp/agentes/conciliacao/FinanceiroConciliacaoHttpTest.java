package br.com.cactusdigital.erp.agentes.conciliacao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.Instant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** Contrato HTTP com a conciliação do financeiro: o token do usuário viaja e o corpo é o que o financeiro espera. */
class FinanceiroConciliacaoHttpTest {

    private MockRestServiceServer servidor;
    private FinanceiroConciliacaoHttp cliente;

    @BeforeEach
    void preparar() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://financeiro");
        servidor = MockRestServiceServer.bindTo(builder).build();
        RestClient http = builder.defaultHeader("Authorization", "Bearer tok-usuario").build();
        cliente = new FinanceiroConciliacaoHttp("http://financeiro") {
            @Override RestClient cliente() { return http; }
        };
        Jwt jwt = Jwt.withTokenValue("tok-usuario").header("alg", "none").claim("empresaId", 1L).issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(60)).build();
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(jwt, null));
    }

    @AfterEach
    void limpar() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void leAsPendenciasIgnorandoCamposDesconhecidos() {
        servidor.expect(requestTo("http://financeiro/api/v1/conciliacao-bancaria/pendencias?contaBancariaId=3"))
                .andExpect(method(HttpMethod.GET)).andExpect(header("Authorization", "Bearer tok-usuario"))
                .andRespond(withSuccess("""
                        {"itensExtratoPendentes":[{"id":1,"dataMovimento":"2026-12-01","historico":"PIX","valor":150.00,"fitId":"x","conciliado":false}],
                         "movimentosPendentes":[{"id":9,"tipoMovimento":"ENTRADA","dataMovimento":"2026-12-02","historico":"Venda","valor":150.00,"saldoPosterior":1}]}
                        """, MediaType.APPLICATION_JSON));

        var p = cliente.pendencias(3L);

        assertThat(p.itensExtratoPendentes()).hasSize(1);
        assertThat(p.movimentosPendentes().get(0).credito()).isTrue();
        servidor.verify();
    }

    @Test
    void conciliaPeloEndpointManualComOMovimento() {
        servidor.expect(requestTo("http://financeiro/api/v1/conciliacao-bancaria/itens/1/conciliar-manual"))
                .andExpect(method(HttpMethod.POST)).andExpect(content().json("{\"movimentoCaixaBancoId\":9}"))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        cliente.conciliar(1L, 9L);

        servidor.verify();
    }
}
