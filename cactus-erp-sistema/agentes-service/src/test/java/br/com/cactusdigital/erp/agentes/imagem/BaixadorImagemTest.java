package br.com.cactusdigital.erp.agentes.imagem;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cactusdigital.erp.common.net.DestinoExterno;
import br.com.cactusdigital.erp.common.net.HttpsFixoNoIp;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.Socket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** O agente segue links vindos de bases externas: nunca pode ser usado para alcançar a rede interna (SSRF). */
class BaixadorImagemTest {

    private final BaixadorImagem baixador = new BaixadorImagem("", false, DestinoExterno.resolvedorDns(), HttpsFixoNoIp.tls());

    private static InetAddress ip(int a, int b, int c, int d) {
        try {
            return InetAddress.getByAddress(new byte[] {(byte) a, (byte) b, (byte) c, (byte) d});
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static Socket resposta(String texto) {
        return new Socket() {
            @Override public InputStream getInputStream() { return new ByteArrayInputStream(texto.getBytes(StandardCharsets.ISO_8859_1)); }
            @Override public OutputStream getOutputStream() { return new ByteArrayOutputStream(); }
            @Override public void setSoTimeout(int t) { }
        };
    }

    @Test
    void conectaNoIpValidadoMesmoSeODnsMudarDepois() {
        int[] consultas = {0};
        List<InetAddress> conectados = new ArrayList<>();
        BaixadorImagem b = new BaixadorImagem("", false, nome -> {
            consultas[0]++;
            return consultas[0] == 1 ? new InetAddress[] {ip(8, 8, 8, 8)} : new InetAddress[] {ip(127, 0, 0, 1)};
        }, (host, porta, ip, ms) -> {
            conectados.add(ip);
            return resposta("HTTP/1.1 200 OK\r\nContent-Type: image/jpeg\r\nContent-Length: 2\r\n\r\nab");
        });
        assertThat(b.baixar("https://cdn.exemplo.com/a.jpg")).isPresent();
        assertThat(conectados).containsExactly(ip(8, 8, 8, 8));
        assertThat(consultas[0]).isEqualTo(1);
    }

    @Test
    void redirecionamentoParaEnderecoInternoEhRecusado() {
        List<InetAddress> conectados = new ArrayList<>();
        BaixadorImagem b = new BaixadorImagem("", false,
                nome -> nome.equals("cdn.exemplo.com") ? new InetAddress[] {ip(8, 8, 8, 8)} : new InetAddress[] {ip(10, 0, 0, 7)},
                (host, porta, ip, ms) -> {
                    conectados.add(ip);
                    return resposta("HTTP/1.1 302 Found\r\nLocation: https://interno.exemplo.com/x\r\n\r\n");
                });
        assertThat(b.baixar("https://cdn.exemplo.com/a.jpg")).isEmpty();
        assertThat(conectados).hasSize(1);
    }

    @Test
    void emProducaoSemListaDeHostsNadaEhBaixado() {
        boolean[] conectou = {false};
        BaixadorImagem prod = new BaixadorImagem("", true, nome -> new InetAddress[] {ip(8, 8, 8, 8)}, (h, p, i, m) -> {
            conectou[0] = true;
            return resposta("");
        });
        assertThat(prod.baixar("https://cdn.exemplo.com/a.jpg")).isEmpty();
        assertThat(conectou[0]).isFalse();
        BaixadorImagem comLista = new BaixadorImagem("cdn.exemplo.com", true, nome -> new InetAddress[] {ip(8, 8, 8, 8)},
                (h, p, i, m) -> resposta("HTTP/1.1 200 OK\r\nContent-Type: image/png\r\nContent-Length: 1\r\n\r\nx"));
        assertThat(comLista.baixar("https://cdn.exemplo.com/a.png")).isPresent();
        assertThat(comLista.baixar("https://outro.com/a.png")).isEmpty();
    }

    @Test
    void recusaHttpSemTls() {
        assertThat(baixador.destinoPermitido(URI.create("http://images.openfoodfacts.org/a.jpg"))).isFalse();
    }

    @Test
    void recusaEnderecosInternos() {
        for (String url : new String[] {"https://localhost/a.jpg", "https://127.0.0.1/a.jpg", "https://10.0.0.5/a.jpg",
                "https://192.168.1.10/a.jpg", "https://169.254.169.254/latest/meta-data", "https://[::1]/a.jpg", "https://0.0.0.0/a.jpg"}) {
            assertThat(baixador.destinoPermitido(URI.create(url))).as(url).isFalse();
        }
    }

    @Test
    void recusaEsquemaEstranhoEUrlSemHost() {
        assertThat(baixador.destinoPermitido(URI.create("file:///etc/passwd"))).isFalse();
        assertThat(baixador.destinoPermitido(URI.create("ftp://exemplo.com/a.jpg"))).isFalse();
        assertThat(baixador.destinoPermitido(URI.create("/so/caminho"))).isFalse();
    }
}
