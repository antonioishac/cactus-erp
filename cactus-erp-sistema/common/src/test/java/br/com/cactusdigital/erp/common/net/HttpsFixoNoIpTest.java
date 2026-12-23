package br.com.cactusdigital.erp.common.net;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.Socket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class HttpsFixoNoIpTest {

    private static final InetAddress PUBLICO = ip(8, 8, 8, 8);

    private static InetAddress ip(int... b) {
        try {
            return InetAddress.getByAddress(new byte[] {(byte) b[0], (byte) b[1], (byte) b[2], (byte) b[3]});
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Socket socketFalso(String resposta, ByteArrayOutputStream pedido) {
        return new Socket() {
            @Override public java.io.InputStream getInputStream() { return new ByteArrayInputStream(resposta.getBytes(StandardCharsets.ISO_8859_1)); }
            @Override public java.io.OutputStream getOutputStream() { return pedido; }
            @Override public void setSoTimeout(int t) { }
        };
    }

    @Test
    void conectaNoIpValidadoEEnviaOHostOriginal() throws Exception {
        AtomicReference<InetAddress> usado = new AtomicReference<>();
        ByteArrayOutputStream pedido = new ByteArrayOutputStream();
        HttpsFixoNoIp.Transporte t = (host, porta, ip, ms) -> {
            usado.set(ip);
            return socketFalso("HTTP/1.1 200 OK\r\nContent-Type: image/png\r\nContent-Length: 3\r\n\r\nabc", pedido);
        };
        var r = HttpsFixoNoIp.obter(t, "cdn.exemplo.com", 443, "/a.png?x=1", PUBLICO, Duration.ofSeconds(2), 100, Map.of("User-Agent", "t"));
        assertThat(usado.get()).isEqualTo(PUBLICO);
        assertThat(new String(r.corpo())).isEqualTo("abc");
        assertThat(r.cabecalho("Content-Type")).isEqualTo("image/png");
        assertThat(pedido.toString(StandardCharsets.US_ASCII)).startsWith("GET /a.png?x=1 HTTP/1.1\r\nHost: cdn.exemplo.com\r\n");
    }

    @Test
    void lePedacosELimitaOTamanho() throws Exception {
        var ok = HttpsFixoNoIp.ler(new ByteArrayInputStream("HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n3\r\nabc\r\n2\r\nde\r\n0\r\n\r\n".getBytes()), 10);
        assertThat(new String(ok.corpo())).isEqualTo("abcde");
        var grande = HttpsFixoNoIp.ler(new ByteArrayInputStream("HTTP/1.1 200 OK\r\nContent-Length: 50\r\n\r\n".getBytes()), 10);
        assertThat(grande.excedeuLimite()).isTrue();
        var semTamanho = HttpsFixoNoIp.ler(new ByteArrayInputStream(("HTTP/1.1 200 OK\r\n\r\n" + "x".repeat(30)).getBytes()), 10);
        assertThat(semTamanho.excedeuLimite()).isTrue();
    }

    @Test
    void redirecionamentoDevolveLocationSemCorpo() throws Exception {
        var r = HttpsFixoNoIp.ler(new ByteArrayInputStream("HTTP/1.1 302 Found\r\nLocation: https://x/y\r\n\r\n".getBytes()), 10);
        assertThat(r.status()).isEqualTo(302);
        assertThat(r.cabecalho("location")).isEqualTo("https://x/y");
    }

    @Test
    void respostaMalformadaEhErro() {
        assertThatThrownBy(() -> HttpsFixoNoIp.ler(new ByteArrayInputStream("lixo\r\n\r\n".getBytes()), 10)).isInstanceOf(IOException.class);
    }

    @Test
    void rebindingNaoMudaODestino() {
        // o resolvedor é consultado uma vez e o IP devolvido é o destino; uma segunda resposta de DNS (privada) não entra
        int[] chamadas = {0};
        var v = DestinoExterno.validar(URI.create("https://cdn.exemplo.com/a.jpg"), List.of(), nome -> {
            chamadas[0]++;
            return chamadas[0] == 1 ? new InetAddress[] {PUBLICO} : new InetAddress[] {ip(127, 0, 0, 1)};
        });
        assertThat(v).isPresent();
        assertThat(v.get().ip()).isEqualTo(PUBLICO);
        assertThat(chamadas[0]).isEqualTo(1);
    }

    @Test
    void recusaPortaDiferenteDe443EEnderecoMisto() {
        assertThat(DestinoExterno.validar(URI.create("https://cdn.exemplo.com:8443/a"), List.of(), n -> new InetAddress[] {PUBLICO})).isEmpty();
        assertThat(DestinoExterno.validar(URI.create("https://cdn.exemplo.com/a"), List.of(), n -> new InetAddress[] {PUBLICO, ip(10, 0, 0, 1)})).isEmpty();
        assertThat(DestinoExterno.validar(URI.create("https://cdn.exemplo.com/a"), List.of("outro.com"), n -> new InetAddress[] {PUBLICO})).isEmpty();
    }

    @Test
    void postaJsonNoIpValidadoComContentLength() throws Exception {
        ByteArrayOutputStream pedido = new ByteArrayOutputStream();
        HttpsFixoNoIp.Transporte t = (host, porta, ip, ms) -> socketFalso(
                "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: 2\r\n\r\n{}", pedido);
        byte[] corpo = "{\"a\":1}".getBytes(StandardCharsets.UTF_8);
        var r = HttpsFixoNoIp.postarJson(t, "api.exemplo.com", 443, "/v1/chat", PUBLICO, Duration.ofSeconds(2), 100,
                Map.of("Authorization", "Bearer x"), corpo);
        String enviado = pedido.toString(StandardCharsets.UTF_8);
        assertThat(enviado).startsWith("POST /v1/chat HTTP/1.1\r\nHost: api.exemplo.com\r\n")
                .contains("Content-Type: application/json").contains("Content-Length: " + corpo.length).endsWith("{\"a\":1}");
        assertThat(r.status()).isEqualTo(200);
        assertThat(new String(r.corpo())).isEqualTo("{}");
    }
}
