package br.com.cactusdigital.erp.agentes.cliente;

import br.com.cactusdigital.erp.common.client.ServiceOAuth2ClientSupport;
import br.com.cactusdigital.erp.common.rest.PageResponse;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.http.client.MultipartBodyBuilder;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Cliente do cadastro-base-service com o token do próprio agentes-service (Client Credentials). Tudo passa pelas APIs
 * públicas do cadastro, então o que o agente faz entra na mesma fila de sincronização do PDV que qualquer edição manual.
 */
@Component
public class CadastroBaseClient {

    private final RestClient http;

    @Autowired
    public CadastroBaseClient(ClientRegistrationRepository registros, OAuth2AuthorizedClientService servico,
            @Value("${cactus.clients.cadastro-base-service.base-url}") String baseUrl) {
        var manager = ServiceOAuth2ClientSupport.authorizedClientManager(registros, servico);
        this.http = ServiceOAuth2ClientSupport.applyBearerToken(RestClient.builder(), manager, "cadastro-base-service")
                .baseUrl(baseUrl).build();
    }

    /** Construtor para testes (RestClient apontando para um servidor falso). */
    public CadastroBaseClient(RestClient http) {
        this.http = http;
    }

    public PageResponse<ProdutoCadastro> produtosSemImagem(int pagina, int tamanho) {
        return http.get().uri("/api/v1/produtos/sem-imagem?page={p}&size={s}&sort=id,asc", pagina, tamanho)
                .retrieve().body(new ParameterizedTypeReference<PageResponse<ProdutoCadastro>>() { });
    }

    /** Produtos ativos com custo/compra/preço (agente de preço), paginados e ordenados por id para a varredura ser estável. */
    public PageResponse<ProdutoPreco> produtosAtivos(int pagina, int tamanho) {
        return http.get().uri("/api/v1/produtos?situacao=ATIVO&page={p}&size={s}&sort=id,asc", pagina, tamanho)
                .retrieve().body(new ParameterizedTypeReference<PageResponse<ProdutoPreco>>() { });
    }

    /** Produtos ativos com NCM, GTIN, unidade, marca e subgrupo (agente de qualidade), ordenados por id. */
    public PageResponse<ProdutoQualidade> produtosParaQualidade(int pagina, int tamanho) {
        return http.get().uri("/api/v1/produtos?situacao=ATIVO&page={p}&size={s}&sort=id,asc", pagina, tamanho)
                .retrieve().body(new ParameterizedTypeReference<PageResponse<ProdutoQualidade>>() { });
    }

    public List<ReferenciaCadastro> unidades() {
        return referencias("/api/v1/produtos-unidade?page=0&size=200&sort=sigla,asc");
    }

    public List<ReferenciaCadastro> marcas() {
        return referencias("/api/v1/produtos-marca?page=0&size=200&sort=nome,asc");
    }

    public List<ReferenciaCadastro> subgrupos() {
        return referencias("/api/v1/produtos-subgrupo?page=0&size=200&sort=nome,asc");
    }

    /** NCM pelo código exato de 8 dígitos; vazio se a tabela não tem esse código. */
    public Optional<ReferenciaCadastro> ncmPorCodigo(String codigo) {
        return referencias("/api/v1/ncm?busca=" + codigo + "&page=0&size=20").stream()
                .filter(n -> codigo.equals(n.codigo())).findFirst();
    }

    private List<ReferenciaCadastro> referencias(String uri) {
        PageResponse<ReferenciaCadastro> pagina = http.get().uri(uri).retrieve()
                .body(new ParameterizedTypeReference<PageResponse<ReferenciaCadastro>>() { });
        return pagina == null || pagina.conteudo() == null ? List.of() : pagina.conteudo();
    }

    private record NomeCliente(String nome) {
    }

    /** Nome do cliente para texto de alerta; vazio se não achar (o alerta sai com o número). */
    public java.util.Optional<String> nomeCliente(Long id) {
        try {
            NomeCliente c = http.get().uri("/api/v1/clientes/{id}", id).retrieve().body(NomeCliente.class);
            return c == null || c.nome() == null || c.nome().isBlank() ? java.util.Optional.empty() : java.util.Optional.of(c.nome().trim());
        } catch (RuntimeException e) {
            return java.util.Optional.empty();
        }
    }

    /** Sobe a foto e devolve a URL pública (a que vai em ProdutoImagem.url). */
    public String enviarFoto(byte[] jpeg) {
        MultipartBodyBuilder corpo = new MultipartBodyBuilder();
        corpo.part("arquivo", new ByteArrayResource(jpeg) {
            @Override
            public String getFilename() {
                return "produto.jpg";
            }
        }).contentType(MediaType.IMAGE_JPEG);
        Map<?, ?> resposta = http.post().uri("/api/v1/produtos/imagens/upload")
                .contentType(MediaType.MULTIPART_FORM_DATA).body(corpo.build()).retrieve().body(Map.class);
        Object url = resposta != null ? resposta.get("url") : null;
        if (url == null) {
            throw new IllegalStateException("O cadastro não devolveu a URL da foto");
        }
        return url.toString();
    }

    public void anexarImagem(Long produtoId, String url, String hash) {
        http.post().uri("/api/v1/produtos/{id}/imagens", produtoId)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("url", url, "hashArquivo", hash, "principal", true, "ordem", 0, "situacao", "ATIVO"))
                .retrieve().toBodilessEntity();
    }

    public void removerImagem(Long produtoId, String url) {
        http.delete().uri(b -> b.path("/api/v1/produtos/{id}/imagens").queryParam("url", url).build(produtoId))
                .retrieve().toBodilessEntity();
    }
}
