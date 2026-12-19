package br.com.cactusdigital.erp.agentes.imagem;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import org.junit.jupiter.api.Test;

/** O agente segue links vindos de bases externas: nunca pode ser usado para alcançar a rede interna (SSRF). */
class BaixadorImagemTest {

    @Test
    void recusaHttpSemTls() {
        assertThat(BaixadorImagem.destinoPermitido(URI.create("http://images.openfoodfacts.org/a.jpg"))).isFalse();
    }

    @Test
    void recusaEnderecosInternos() {
        for (String url : new String[] {"https://localhost/a.jpg", "https://127.0.0.1/a.jpg", "https://10.0.0.5/a.jpg",
                "https://192.168.1.10/a.jpg", "https://169.254.169.254/latest/meta-data", "https://[::1]/a.jpg", "https://0.0.0.0/a.jpg"}) {
            assertThat(BaixadorImagem.destinoPermitido(URI.create(url))).as(url).isFalse();
        }
    }

    @Test
    void recusaEsquemaEstranhoEUrlSemHost() {
        assertThat(BaixadorImagem.destinoPermitido(URI.create("file:///etc/passwd"))).isFalse();
        assertThat(BaixadorImagem.destinoPermitido(URI.create("ftp://exemplo.com/a.jpg"))).isFalse();
        assertThat(BaixadorImagem.destinoPermitido(URI.create("/so/caminho"))).isFalse();
    }
}
