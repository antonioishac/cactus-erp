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
}
