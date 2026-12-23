package br.com.cactuserp.pdv.service;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@SuppressWarnings({"unchecked", "rawtypes"})
class DiagnosticoConexaoSincronizacaoServiceTest {

    private static final String SEGREDO = "segredo-ultra-secreto";

    private HttpResponse<String> resp(int status, String corpo) {
        HttpResponse<String> r = mock(HttpResponse.class);
        when(r.statusCode()).thenReturn(status);
        when(r.body()).thenReturn(corpo);
        return r;
    }

    private DiagnosticoConexaoSincronizacaoService svc(HttpClient http, boolean habilitado, String loja, String id, String secret) {
        return new DiagnosticoConexaoSincronizacaoService(http, habilitado, "http://erp:8087", "http://auth:8082/oauth2/token", loja, id, secret);
    }

    @Test
    void desligada() {
        var r = svc(mock(HttpClient.class), false, "1", "c", SEGREDO).testar();
        assertThat(r.ok()).isFalse();
        assertThat(r.frase()).contains("desligada").doesNotContain(SEGREDO);
    }

    @Test
    void variaveisAusentes() {
        var r = svc(mock(HttpClient.class), true, "", "c", "").testar();
        assertThat(r.frase()).contains("CACTUS_SYNC_LOJA_ID").contains("CACTUS_SYNC_CLIENT_SECRET").doesNotContain("CLIENT_ID,");
    }

    @Test
    void tokenInalcancavel() throws Exception {
        HttpClient http = mock(HttpClient.class);
        when(http.send(any(HttpRequest.class), any())).thenThrow(new IOException("refused"));
        assertThat(svc(http, true, "1", "c", SEGREDO).testar().frase()).contains("Servidor de login").contains("inalcançável");
    }

    @Test
    void secretInvalido() throws Exception {
        HttpClient http = mock(HttpClient.class);
        HttpResponse r401 = resp(401, "{}");
        when(http.send(any(HttpRequest.class), any())).thenReturn(r401);
        var r = svc(http, true, "1", "c", SEGREDO).testar();
        assertThat(r.ok()).isFalse();
        assertThat(r.frase()).contains("client ou secret inválido").doesNotContain(SEGREDO);
    }

    @Test
    void erpInalcancavel() throws Exception {
        HttpClient http = mock(HttpClient.class);
        HttpResponse tk = resp(200, "{\"access_token\":\"tok-abc\"}");
        when(http.send(any(HttpRequest.class), any()))
                .thenReturn(tk)
                .thenThrow(new IOException("refused"));
        var r = svc(http, true, "1", "c", SEGREDO).testar();
        assertThat(r.frase()).contains("sincronizacao-service").contains("inalcançável").doesNotContain("tok-abc");
    }

    @Test
    void lojaSemPermissao() throws Exception {
        HttpClient http = mock(HttpClient.class);
        HttpResponse tk = resp(200, "{\"access_token\":\"t\"}");
        HttpResponse r403 = resp(403, "");
        when(http.send(any(HttpRequest.class), any())).thenReturn(tk, r403);
        assertThat(svc(http, true, "9", "c", SEGREDO).testar().frase()).contains("Loja sem permissão").contains("9");
    }

    @Test
    void okComContagem() throws Exception {
        HttpClient http = mock(HttpClient.class);
        HttpResponse tk = resp(200, "{\"access_token\":\"t\"}");
        HttpResponse feed = resp(200, "{\"conteudo\":[],\"totalRegistros\":42}");
        when(http.send(any(HttpRequest.class), any())).thenReturn(tk, feed);
        var r = svc(http, true, "1", "c", SEGREDO).testar();
        assertThat(r.ok()).isTrue();
        assertThat(r.frase()).contains("42 produto(s)");
    }
}
