package br.com.cactusdigital.erp.mobile.push;

import static br.com.cactusdigital.erp.mobile.push.WebPushCriptografia.base64Url;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.Signature;
import java.security.interfaces.ECPrivateKey;
import java.time.Instant;

/** Token VAPID (RFC 8292): JWT ES256 que diz ao serviço de push quem está enviando. */
final class VapidJwt {

    private static final long VALIDADE_SEGUNDOS = 12 * 3600L;

    private VapidJwt() {}

    static String gerar(String endpoint, String contato, ECPrivateKey chavePrivada, Instant agora) throws GeneralSecurityException {
        URI uri = URI.create(endpoint);
        String audiencia = uri.getScheme() + "://" + uri.getAuthority();
        String cabecalho = "{\"typ\":\"JWT\",\"alg\":\"ES256\"}";
        String corpo = "{\"aud\":\"" + audiencia + "\",\"exp\":" + (agora.getEpochSecond() + VALIDADE_SEGUNDOS)
                + ",\"sub\":\"" + contato.replace("\"", "") + "\"}";
        String assinavel = base64Url(cabecalho.getBytes(StandardCharsets.UTF_8)) + "." + base64Url(corpo.getBytes(StandardCharsets.UTF_8));
        Signature assinatura = Signature.getInstance("SHA256withECDSAinP1363Format");
        assinatura.initSign(chavePrivada);
        assinatura.update(assinavel.getBytes(StandardCharsets.US_ASCII));
        return assinavel + "." + base64Url(assinatura.sign());
    }
}
