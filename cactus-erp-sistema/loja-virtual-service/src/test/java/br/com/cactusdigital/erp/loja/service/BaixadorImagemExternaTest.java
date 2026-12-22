package br.com.cactusdigital.erp.loja.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import org.junit.jupiter.api.Test;

/** Proteção contra SSRF na cópia de fotos do ERP: só https para endereço público. Sem rede (IPs literais). */
class BaixadorImagemExternaTest {

    private final BaixadorImagemExterna baixador = new BaixadorImagemExterna("");

    private boolean aceita(String url) throws Exception {
        return baixador.aceita(URI.create(url));
    }

    @Test
    void recusaEnderecosInternosEMetadataDeNuvem() throws Exception {
        assertThat(aceita("https://127.0.0.1/a.jpg")).isFalse();
        assertThat(aceita("https://localhost/a.jpg")).isFalse();
        assertThat(aceita("https://10.1.2.3/a.jpg")).isFalse();
        assertThat(aceita("https://192.168.0.10/a.jpg")).isFalse();
        assertThat(aceita("https://172.16.5.5/a.jpg")).isFalse();
        assertThat(aceita("https://169.254.169.254/latest/meta-data")).isFalse();
        assertThat(aceita("https://100.64.0.1/a.jpg")).isFalse();
        assertThat(aceita("https://[::1]/a.jpg")).isFalse();
        assertThat(aceita("https://[fd00::1]/a.jpg")).isFalse();
        assertThat(aceita("https://0.0.0.0/a.jpg")).isFalse();
    }

    @Test
    void recusaEsquemaQueNaoSejaHttpsECredencialNaUrl() throws Exception {
        assertThat(aceita("http://8.8.8.8/a.jpg")).isFalse();
        assertThat(aceita("file:///etc/passwd")).isFalse();
        assertThat(aceita("ftp://8.8.8.8/a.jpg")).isFalse();
        assertThat(aceita("https://usuario:senha@8.8.8.8/a.jpg")).isFalse();
    }

    @Test
    void aceitaEnderecoPublico() throws Exception {
        assertThat(aceita("https://8.8.8.8/a.jpg")).isTrue();
    }

    @Test
    void listaDeHostsPermitidosRestringeAindaMais() throws Exception {
        BaixadorImagemExterna restrito = new BaixadorImagemExterna("cdn.exemplo.com.br, outro.com");
        assertThat(restrito.aceita(URI.create("https://8.8.8.8/a.jpg"))).isFalse();
    }

    @Test
    void urlInvalidaOuNulaNaoQuebra() {
        assertThat(baixador.baixar(null)).isEmpty();
        assertThat(baixador.baixar("não é url")).isEmpty();
        assertThat(baixador.baixar("https://127.0.0.1/a.jpg")).isEmpty();
    }

    @Test
    void emProducaoSemListaDeHostsNadaEhBaixado() {
        boolean[] conectou = {false};
        BaixadorImagemExterna prod = new BaixadorImagemExterna("", true, n -> new java.net.InetAddress[0], (h, p, i, m) -> {
            conectou[0] = true;
            throw new java.io.IOException("não deveria conectar");
        });
        assertThat(prod.baixar("https://8.8.8.8/a.jpg")).isEmpty();
        assertThat(conectou[0]).isFalse();
    }

    @Test
    void conectaNoIpJaValidadoSemNovaConsultaDeDns() {
        int[] consultas = {0};
        java.util.List<java.net.InetAddress> conectados = new java.util.ArrayList<>();
        BaixadorImagemExterna b = new BaixadorImagemExterna("", false, n -> {
            consultas[0]++;
            try {
                return new java.net.InetAddress[] {java.net.InetAddress.getByAddress(new byte[] {8, 8, 8, 8})};
            } catch (java.io.IOException e) {
                throw new IllegalStateException(e);
            }
        }, (h, p, i, m) -> {
            conectados.add(i);
            return new java.net.Socket() {
                @Override public java.io.InputStream getInputStream() {
                    return new java.io.ByteArrayInputStream("HTTP/1.1 200 OK\r\nContent-Length: 2\r\n\r\nab".getBytes());
                }
                @Override public java.io.OutputStream getOutputStream() { return new java.io.ByteArrayOutputStream(); }
                @Override public void setSoTimeout(int t) { }
            };
        });
        assertThat(b.baixar("https://cdn.exemplo.com/a.jpg")).isPresent();
        assertThat(consultas[0]).isEqualTo(1);
        assertThat(conectados).hasSize(1);
        assertThat(conectados.get(0).getHostAddress()).isEqualTo("8.8.8.8");
    }
}
