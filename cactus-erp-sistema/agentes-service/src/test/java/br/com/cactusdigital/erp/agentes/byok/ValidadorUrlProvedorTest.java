package br.com.cactusdigital.erp.agentes.byok;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import java.net.InetAddress;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

class ValidadorUrlProvedorTest {

    private static InetAddress ip(int a, int b, int c, int d) {
        try {
            return InetAddress.getByAddress(new byte[] {(byte) a, (byte) b, (byte) c, (byte) d});
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static final Function<String, InetAddress[]> PUBLICO = nome -> new InetAddress[] {ip(8, 8, 8, 8)};

    @Test
    void aceitaHttpsPublicoNaListaPermitida() {
        var v = new ValidadorUrlProvedor("api.openai.com", true, PUBLICO).validar("https://api.openai.com/v1");
        assertThat(v.host()).isEqualTo("api.openai.com");
        assertThat(v.caminhoEQuery()).isEqualTo("/v1");
    }

    @Test
    void recusaHttpPortaCredencialQueryEHostForaDaLista() {
        var v = new ValidadorUrlProvedor("api.openai.com", true, PUBLICO);
        for (String url : new String[] {"http://api.openai.com/v1", "https://api.openai.com:8443/v1", "https://u:p@api.openai.com/v1",
                "https://api.openai.com/v1?x=1", "https://evil.com/v1", "ftp://api.openai.com", "isto não é url", "", null}) {
            assertThatThrownBy(() -> v.validar(url)).as(String.valueOf(url)).isInstanceOf(BusinessException.class);
        }
    }

    @Test
    void recusaHostQueResolveParaEnderecoInterno() {
        for (InetAddress interno : new InetAddress[] {ip(127, 0, 0, 1), ip(10, 0, 0, 5), ip(192, 168, 1, 1), ip(169, 254, 169, 254), ip(172, 16, 0, 1)}) {
            var v = new ValidadorUrlProvedor("", false, nome -> new InetAddress[] {interno});
            assertThatThrownBy(() -> v.validar("https://llm.exemplo.com/v1")).as(interno.getHostAddress()).isInstanceOf(BusinessException.class);
        }
    }

    @Test
    void recusaSeUmDosEnderecosEhInterno() {
        var v = new ValidadorUrlProvedor("", false, nome -> new InetAddress[] {ip(8, 8, 8, 8), ip(10, 0, 0, 1)});
        assertThatThrownBy(() -> v.validar("https://llm.exemplo.com/v1")).isInstanceOf(BusinessException.class);
    }

    @Test
    void emProdSemListaDeHostsNadaPassa() {
        var v = new ValidadorUrlProvedor("", true, PUBLICO);
        assertThatThrownBy(() -> v.validar("https://api.openai.com/v1")).isInstanceOf(BusinessException.class);
    }

    @Test
    void foraDeProdSemListaAceitaQualquerHostPublico() {
        assertThat(new ValidadorUrlProvedor("", false, PUBLICO).validar("https://llm.exemplo.com/v1").host()).isEqualTo("llm.exemplo.com");
    }
}
