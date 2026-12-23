package br.com.cactusdigital.erp.agentes.llm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.cactusdigital.erp.agentes.byok.ValidadorUrlProvedor;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.net.HttpsFixoNoIp;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Sem rede: o transporte é falso. Confere o que sai (caminho, IP validado, chave só no cabeçalho) e a leitura dos tokens. */
class OpenAiCompativelModeloTest {

    private static InetAddress ip(int a, int b, int c, int d) {
        try {
            return InetAddress.getByAddress(new byte[] {(byte) a, (byte) b, (byte) c, (byte) d});
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static HttpsFixoNoIp.Transporte transporte(String resposta, ByteArrayOutputStream pedido, List<InetAddress> conectados) {
        return (host, porta, ip, ms) -> {
            conectados.add(ip);
            return new Socket() {
                @Override public InputStream getInputStream() { return new ByteArrayInputStream(resposta.getBytes(StandardCharsets.UTF_8)); }
                @Override public OutputStream getOutputStream() { return pedido; }
                @Override public void setSoTimeout(int t) { }
            };
        };
    }

    private static String http(int status, String corpo) {
        return "HTTP/1.1 " + status + " X\r\nContent-Type: application/json\r\nContent-Length: " + corpo.getBytes(StandardCharsets.UTF_8).length
                + "\r\n\r\n" + corpo;
    }

    private static final ValidadorUrlProvedor VALIDADOR =
            new ValidadorUrlProvedor("llm.exemplo.com", true, nome -> new InetAddress[] {ip(8, 8, 8, 8)});

    @Test
    void enviaNoIpValidadoELeTextoETokens() {
        ByteArrayOutputStream pedido = new ByteArrayOutputStream();
        List<InetAddress> conectados = new ArrayList<>();
        var modelo = new OpenAiCompativelModelo(VALIDADOR, transporte(http(200,
                "{\"choices\":[{\"message\":{\"content\":\"ok\"}}],\"usage\":{\"prompt_tokens\":12,\"completion_tokens\":3}}"),
                pedido, conectados), "https://llm.exemplo.com/v1/", "sk-segredo-9999", "gpt-x", 16);

        RespostaModelo r = modelo.responder("sistema", "usuario");

        assertThat(r.texto()).isEqualTo("ok");
        assertThat(r.tokensEntrada()).isEqualTo(12);
        assertThat(r.tokensSaida()).isEqualTo(3);
        assertThat(conectados).containsExactly(ip(8, 8, 8, 8));
        String enviado = pedido.toString(StandardCharsets.UTF_8);
        assertThat(enviado).startsWith("POST /v1/chat/completions HTTP/1.1").contains("Authorization: Bearer sk-segredo-9999")
                .contains("\"model\":\"gpt-x\"").contains("\"max_tokens\":16");
        assertThat(enviado.substring(enviado.indexOf("\r\n\r\n"))).doesNotContain("sk-segredo-9999");
    }

    @Test
    void erroDoProvedorNaoVazaChaveNemCorpo() {
        var modelo = new OpenAiCompativelModelo(VALIDADOR,
                transporte(http(401, "{\"error\":\"invalid key sk-segredo-9999\"}"), new ByteArrayOutputStream(), new ArrayList<>()),
                "https://llm.exemplo.com/v1", "sk-segredo-9999", "gpt-x", 16);
        assertThatThrownBy(() -> modelo.responder("s", "u")).isInstanceOf(IllegalStateException.class)
                .hasMessage("O provedor respondeu HTTP 401");
    }

    @Test
    void redirecionamentoNaoEhSeguido() {
        var modelo = new OpenAiCompativelModelo(VALIDADOR,
                transporte("HTTP/1.1 302 Found\r\nLocation: http://10.0.0.1/\r\n\r\n", new ByteArrayOutputStream(), new ArrayList<>()),
                "https://llm.exemplo.com/v1", "k-12345678", "m", 16);
        assertThatThrownBy(() -> modelo.responder("s", "u")).isInstanceOf(IllegalStateException.class).hasMessageContaining("302");
    }

    @Test
    void urlForaDaListaEhRecusadaAntesDeConectar() {
        List<InetAddress> conectados = new ArrayList<>();
        var modelo = new OpenAiCompativelModelo(VALIDADOR, transporte(http(200, "{}"), new ByteArrayOutputStream(), conectados),
                "https://interno.exemplo.com/v1", "k-12345678", "m", 16);
        assertThatThrownBy(() -> modelo.responder("s", "u")).isInstanceOf(BusinessException.class);
        assertThat(conectados).isEmpty();
    }

    @Test
    void imagemVaiComoDataUri() {
        ByteArrayOutputStream pedido = new ByteArrayOutputStream();
        var modelo = new OpenAiCompativelModelo(VALIDADOR, transporte(http(200, "{\"choices\":[{\"message\":{\"content\":\"sim\"}}]}"),
                pedido, new ArrayList<>()), "https://llm.exemplo.com/v1", "k-12345678", "m", 16);
        assertThat(modelo.responderComImagem("s", "é o produto?", new byte[] {1, 2, 3}, "image/png").texto()).isEqualTo("sim");
        assertThat(pedido.toString(StandardCharsets.UTF_8)).contains("data:image/png;base64,AQID");
    }

    @Test
    void naoOferecechamadaDeFerramentas() {
        var modelo = new OpenAiCompativelModelo(VALIDADOR, transporte("", new ByteArrayOutputStream(), new ArrayList<>()),
                "https://llm.exemplo.com/v1", "k-12345678", "m", 16);
        assertThatThrownBy(() -> modelo.conversarComFerramentas("s", "u", new Object())).isInstanceOf(UnsupportedOperationException.class);
    }
}
