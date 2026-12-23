package br.com.cactuserp.pdv.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/**
 * "Testar conexão" da tela de sincronização: percorre passo a passo (configuração → token →
 * ERP → permissão da loja → feed de produtos) e devolve UMA frase dizendo onde falha.
 * Só leitura; nunca grava nem loga token/segredo.
 */
@Service
public class DiagnosticoConexaoSincronizacaoService {

    public record Resultado(boolean ok, String frase) { }

    private final HttpClient http;
    private final ObjectMapper mapper = new ObjectMapper();
    private final boolean habilitado;
    private final String erpUrl;
    private final String tokenUrl;
    private final String lojaId;
    private final String clientId;
    private final String clientSecret;

    @Autowired
    public DiagnosticoConexaoSincronizacaoService(@Value("${cactus.pdv.sync.habilitado:false}") boolean habilitado,
                                                  @Value("${cactus.pdv.sync.erp-url:}") String erpUrl,
                                                  @Value("${cactus.pdv.sync.token-url:}") String tokenUrl,
                                                  @Value("${cactus.pdv.sync.loja-id:}") String lojaId,
                                                  @Value("${cactus.pdv.sync.client-id:}") String clientId,
                                                  @Value("${cactus.pdv.sync.client-secret:}") String clientSecret) {
        this(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build(),
                habilitado, erpUrl, tokenUrl, lojaId, clientId, clientSecret);
    }

    DiagnosticoConexaoSincronizacaoService(HttpClient http, boolean habilitado, String erpUrl, String tokenUrl,
                                           String lojaId, String clientId, String clientSecret) {
        this.http = http;
        this.habilitado = habilitado;
        this.erpUrl = erpUrl;
        this.tokenUrl = tokenUrl;
        this.lojaId = lojaId;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
    }

    public Resultado testar() {
        // (a) configuração
        if (!habilitado) {
            return new Resultado(false, "Sincronização desligada: defina CACTUS_SYNC_HABILITADO=true (use o executar-pdv-sync.cmd com o sync.env).");
        }
        List<String> faltando = new ArrayList<>();
        if (vazio(lojaId)) faltando.add("CACTUS_SYNC_LOJA_ID");
        if (vazio(clientId)) faltando.add("CACTUS_SYNC_CLIENT_ID");
        if (vazio(clientSecret)) faltando.add("CACTUS_SYNC_CLIENT_SECRET");
        if (!faltando.isEmpty()) {
            return new Resultado(false, "Variáveis ausentes: " + String.join(", ", faltando) + " (preencha o sync.env).");
        }
        // (b) token
        String token;
        try {
            String basic = Base64.getEncoder().encodeToString((clientId + ":" + clientSecret).getBytes(StandardCharsets.UTF_8));
            String corpo = "grant_type=client_credentials&scope=internal";
            HttpResponse<String> r = http.send(HttpRequest.newBuilder(URI.create(tokenUrl)).timeout(Duration.ofSeconds(10))
                    .header("Authorization", "Basic " + basic).header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(corpo)).build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (r.statusCode() == 400 || r.statusCode() == 401) {
                return new Resultado(false, "Token recusado (" + r.statusCode() + "): client ou secret inválido — gere/confira o client da loja no ERP.");
            }
            if (r.statusCode() / 100 != 2) {
                return new Resultado(false, "Servidor de login respondeu " + r.statusCode() + " ao pedir o token.");
            }
            token = mapper.readTree(r.body()).path("access_token").asText(null);
            if (token == null) return new Resultado(false, "Servidor de login não devolveu o token.");
        } catch (IOException | IllegalArgumentException e) {
            return new Resultado(false, "Servidor de login (seguranca-service) inalcançável em " + tokenUrl + ".");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new Resultado(false, "Teste interrompido.");
        }
        // (c)(d)(e) ERP / permissão / feed
        try {
            HttpResponse<String> r = http.send(HttpRequest.newBuilder(URI.create(erpUrl + "/api/v1/sync/produtos?lojaId="
                            + URLEncoder.encode(lojaId, StandardCharsets.UTF_8) + "&pagina=0"))
                    .timeout(Duration.ofSeconds(15)).header("Authorization", "Bearer " + token).header("Accept", "application/json")
                    .GET().build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            int s = r.statusCode();
            if (s == 403) return new Resultado(false, "Loja sem permissão: o client não tem acesso à loja " + lojaId + " (403) — confira CACTUS_SYNC_LOJA_ID.");
            if (s == 401) return new Resultado(false, "O ERP recusou o token (401) — confira se o ERP usa o mesmo servidor de login.");
            if (s / 100 != 2) return new Resultado(false, "ERP (sincronizacao-service) respondeu " + s + " ao buscar produtos.");
            JsonNode json = mapper.readTree(r.body());
            long total = json.path("totalRegistros").asLong(json.path("conteudo").size());
            return new Resultado(true, "Tudo certo: " + total + " produto(s) disponível(is) no feed da loja " + lojaId + ".");
        } catch (IOException | IllegalArgumentException e) {
            return new Resultado(false, "ERP (sincronizacao-service) inalcançável em " + erpUrl + ".");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new Resultado(false, "Teste interrompido.");
        }
    }

    private static boolean vazio(String s) { return s == null || s.isBlank(); }
}
