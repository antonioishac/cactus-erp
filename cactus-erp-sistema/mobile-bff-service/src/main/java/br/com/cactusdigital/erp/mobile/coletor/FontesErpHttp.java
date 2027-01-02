package br.com.cactusdigital.erp.mobile.coletor;

import br.com.cactusdigital.erp.common.client.ServiceOAuth2ClientSupport;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
@ConditionalOnExpression("${cactus.mobile.coletor.habilitado:false} or ${cactus.mobile.resumo.habilitado:false}")
class FontesErpHttp implements FontesErp {

    private final RestClient estoque;
    private final RestClient financeiro;
    private final RestClient fiscal;
    private final RestClient bi;
    private final RestClient sincronizacao;
    private final RestClient producao;

    FontesErpHttp(ClientRegistrationRepository registros, OAuth2AuthorizedClientService clientes,
            @Value("${cactus.clients.estoque}") String estoqueUrl,
            @Value("${cactus.clients.financeiro}") String financeiroUrl,
            @Value("${cactus.clients.fiscal}") String fiscalUrl,
            @Value("${cactus.clients.bi}") String biUrl,
            @Value("${cactus.clients.sincronizacao}") String sincronizacaoUrl,
            @Value("${cactus.clients.producao}") String producaoUrl) {
        var manager = ServiceOAuth2ClientSupport.authorizedClientManager(registros, clientes);
        this.estoque = ServiceOAuth2ClientSupport.applyBearerToken(RestClient.builder(), manager, "erp").baseUrl(estoqueUrl).build();
        this.financeiro = ServiceOAuth2ClientSupport.applyBearerToken(RestClient.builder(), manager, "erp").baseUrl(financeiroUrl).build();
        this.fiscal = ServiceOAuth2ClientSupport.applyBearerToken(RestClient.builder(), manager, "erp").baseUrl(fiscalUrl).build();
        this.bi = ServiceOAuth2ClientSupport.applyBearerToken(RestClient.builder(), manager, "erp").baseUrl(biUrl).build();
        this.sincronizacao = ServiceOAuth2ClientSupport.applyBearerToken(RestClient.builder(), manager, "erp").baseUrl(sincronizacaoUrl).build();
        this.producao = ServiceOAuth2ClientSupport.applyBearerToken(RestClient.builder(), manager, "erp").baseUrl(producaoUrl).build();
    }

    private record Pagina(List<Nota> conteudo) {}

    private record PaginaPdv(List<RegistroPdv> conteudo) {}

    @Override
    public List<RegistroPdv> registrosPdv(Long empresaId, String status, String ordem) {
        // loja = empresa no sincronizacao-service: o filtro lojaId é o isolamento
        return sincronizacao.get()
                .uri("/api/v1/sync/registros?status={s}&lojaId={e}&size=50&sort=dataCriacao,{o}", status, empresaId, ordem)
                .retrieve().body(PaginaPdv.class).conteudo();
    }

    private record PaginaPerfil(List<Perfil> conteudo) {}

    @Override
    public List<Perfil> perfisPreco(Long empresaId) {
        return producao.get().uri("/api/v1/perfis-preco?empresaId={e}&size=100", empresaId)
                .retrieve().body(PaginaPerfil.class).conteudo();
    }

    @Override
    public AlertaMargem margens(Long perfilId) {
        return producao.get().uri("/api/v1/precos/alertas?perfilId={p}", perfilId).retrieve().body(AlertaMargem.class);
    }

    private record PaginaLote(List<Lote> conteudo) {}

    @Override
    public List<Lote> lotesVencendo(Long empresaId, int dias) {
        return estoque.get()
                .uri("/api/v1/lotes/vencimento?empresaId={e}&dias={d}&size=500", empresaId, dias)
                .retrieve().body(PaginaLote.class).conteudo();
    }

    private record Faturamento(int quantidadeVendas) {}

    @Override
    public int vendasNoDia(Long empresaId, LocalDate dia) {
        return bi.get()
                .uri("/api/v1/indicadores/faturamento?empresaId={e}&dataInicio={i}&dataFim={f}", empresaId, dia, dia)
                .retrieve().body(Faturamento.class).quantidadeVendas();
    }

    @Override
    public int saldosNegativos(Long empresaId) {
        return estoque.get()
                .uri("/api/v1/insights/estoque-negativo?empresaId={e}", empresaId)
                .retrieve().body(Object[].class).length;
    }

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
