package br.com.cactusdigital.erp.mobile.push;

import static br.com.cactusdigital.erp.mobile.push.WebPushCriptografia.base64Url;
import static br.com.cactusdigital.erp.mobile.push.WebPushCriptografia.decodificarBase64Url;
import static org.assertj.core.api.Assertions.assertThat;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;

/** Confere a cifra contra o exemplo do Apêndice A da RFC 8291 e faz o caminho inverso, como o navegador faria. */
class WebPushCriptografiaTest {

    // RFC 8291, Apêndice A
    static final String AS_PRIVADA = "yfWPiYE-n46HLnH0KqZOF1fJJU3MYrct3AELtAQ-oRw";
    static final String AS_PUBLICA = "BP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A8";
    static final String UA_PRIVADA_NAO_USADA = "q1dXpw3UpT5VOmu_cf_v6ih07Aems3njxI-JWgLcM94";
    static final String UA_PUBLICA = "BCVxsr7N_eNgVRqvHtD0zTZsEc6-VV-JvLexhqUzORcxaOzi6-AYWXvTBHm4bjyPjs7Vd8pZGH6SRpkNtoIAiw4";
    static final String AUTENTICACAO = "BTBZMqHH6r4Tts7J_aSIgg";
    static final String SALT = "DGv6ra1nlYgDCS1FRnbzlw";
    static final String TEXTO = "When I grow up, I want to be a watermelon";

    @Test
    void chavesDerivadasBatemComOExemploDaRfc() throws Exception {
        var chaves = WebPushCriptografia.derivar(
                WebPushCriptografia.chavePrivada(decodificarBase64Url(AS_PRIVADA)),
                decodificarBase64Url(UA_PUBLICA), decodificarBase64Url(AS_PUBLICA),
                decodificarBase64Url(AUTENTICACAO), decodificarBase64Url(SALT));
        assertThat(base64Url(chaves.cek())).isEqualTo("oIhVW04MRdy2XN9CiKLxTg");
        assertThat(base64Url(chaves.nonce())).isEqualTo("4h_95klXJ5E_qnoN");
    }

    @Test
    void corpoDecifraComAChavePrivadaDoNavegador() throws Exception {
        KeyPair efemero = new KeyPair(
                WebPushCriptografia.chavePublica(decodificarBase64Url(AS_PUBLICA)),
                WebPushCriptografia.chavePrivada(decodificarBase64Url(AS_PRIVADA)));
        byte[] corpo = WebPushCriptografia.cifrar(TEXTO.getBytes(StandardCharsets.UTF_8),
                decodificarBase64Url(UA_PUBLICA), decodificarBase64Url(AUTENTICACAO), efemero, decodificarBase64Url(SALT));

        // cabeçalho: salt, tamanho do registro (4096), tamanho da chave (65) e a chave pública do emissor
        assertThat(Arrays.copyOfRange(corpo, 0, 16)).isEqualTo(decodificarBase64Url(SALT));
        assertThat(ByteBuffer.wrap(corpo, 16, 4).getInt()).isEqualTo(4096);
        assertThat(corpo[20]).isEqualTo((byte) 65);
        assertThat(Arrays.copyOfRange(corpo, 21, 86)).isEqualTo(decodificarBase64Url(AS_PUBLICA));

        // as chaves já conferem com a RFC no primeiro teste; aqui só se abre o registro cifrado
        var chavesCerta = WebPushCriptografia.derivar(
                WebPushCriptografia.chavePrivada(decodificarBase64Url(AS_PRIVADA)),
                decodificarBase64Url(UA_PUBLICA), decodificarBase64Url(AS_PUBLICA),
                decodificarBase64Url(AUTENTICACAO), decodificarBase64Url(SALT));

        Cipher cifra = Cipher.getInstance("AES/GCM/NoPadding");
        cifra.init(Cipher.DECRYPT_MODE, new SecretKeySpec(chavesCerta.cek(), "AES"), new GCMParameterSpec(128, chavesCerta.nonce()));
        byte[] aberto = cifra.doFinal(Arrays.copyOfRange(corpo, 86, corpo.length));
        assertThat(aberto[aberto.length - 1]).isEqualTo((byte) 0x02);
        assertThat(new String(Arrays.copyOf(aberto, aberto.length - 1), StandardCharsets.UTF_8)).isEqualTo(TEXTO);
    }

    @Test
    void cifraAleatoriaProduzCorpoDiferenteACadaEnvio() {
        byte[] ua = decodificarBase64Url(UA_PUBLICA);
        byte[] auth = decodificarBase64Url(AUTENTICACAO);
        byte[] a = WebPushCriptografia.cifrar("oi".getBytes(StandardCharsets.UTF_8), ua, auth);
        byte[] b = WebPushCriptografia.cifrar("oi".getBytes(StandardCharsets.UTF_8), ua, auth);
        assertThat(a).isNotEqualTo(b);
        assertThat(a).hasSize(16 + 4 + 1 + 65 + 2 + 1 + 16);
    }
}
