package br.com.cactusdigital.erp.mobile.push;

import br.com.cactusdigital.erp.mobile.entity.PushAssinatura;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.GeneralSecurityException;
import java.security.interfaces.ECPrivateKey;
import java.time.Duration;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Envia uma mensagem de Web Push a uma assinatura. Só funciona com as chaves VAPID configuradas
 * ({@code CACTUS_MOBILE_VAPID_PUBLICA}/{@code _PRIVADA}); sem elas {@link #habilitado()} é falso e nada é enviado.
 */
@Component
public class WebPushEnvio {

    private static final Logger log = LoggerFactory.getLogger(WebPushEnvio.class);

    /** Resultado de um envio: a assinatura some do banco quando o serviço de push diz que ela não existe mais. */
    public enum Resultado { ENVIADO, ASSINATURA_EXPIRADA, FALHOU }

    private final String chavePublica;
    private final ECPrivateKey chavePrivada;
    private final String contato;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    public WebPushEnvio(
            @Value("${cactus.mobile.push.vapid-publica:}") String chavePublica,
            @Value("${cactus.mobile.push.vapid-privada:}") String chavePrivada,
            @Value("${cactus.mobile.push.contato:mailto:admin@cactus.local}") String contato) {
        this.chavePublica = chavePublica.trim();
        this.contato = contato;
        ECPrivateKey privada = null;
        if (!this.chavePublica.isEmpty() && !chavePrivada.isBlank()) {
            try {
                privada = WebPushCriptografia.chavePrivada(WebPushCriptografia.decodificarBase64Url(chavePrivada.trim()));
            } catch (GeneralSecurityException | IllegalArgumentException e) {
                log.error("Chave VAPID privada inválida; o push fica desligado: {}", e.getMessage());
            }
        }
        this.chavePrivada = privada;
    }

    public boolean habilitado() {
        return chavePrivada != null;
    }

    public String chavePublica() {
        return chavePublica;
    }

    public Resultado enviar(PushAssinatura assinatura, byte[] mensagem) {
        if (!habilitado()) {
            return Resultado.FALHOU;
        }
        try {
            byte[] corpo = WebPushCriptografia.cifrar(
                    mensagem,
                    WebPushCriptografia.decodificarBase64Url(assinatura.getChaveP256dh()),
                    WebPushCriptografia.decodificarBase64Url(assinatura.getSegredoAuth()));
            String token = VapidJwt.gerar(assinatura.getEndpoint(), contato, chavePrivada, Instant.now());
            HttpRequest pedido = HttpRequest.newBuilder(URI.create(assinatura.getEndpoint()))
                    .timeout(Duration.ofSeconds(15))
                    .header("Content-Encoding", "aes128gcm")
                    .header("Content-Type", "application/octet-stream")
                    .header("TTL", "3600")
                    .header("Urgency", "high")
                    .header("Authorization", "vapid t=" + token + ", k=" + chavePublica)
                    .POST(HttpRequest.BodyPublishers.ofByteArray(corpo))
                    .build();
            int status = http.send(pedido, HttpResponse.BodyHandlers.discarding()).statusCode();
            if (status == 404 || status == 410) {
                return Resultado.ASSINATURA_EXPIRADA;
            }
            if (status >= 200 && status < 300) {
                return Resultado.ENVIADO;
            }
            log.warn("Serviço de push respondeu {} para a assinatura {}", status, assinatura.getId());
            return Resultado.FALHOU;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Resultado.FALHOU;
        } catch (Exception e) {
            log.warn("Falha ao enviar push da assinatura {}: {}", assinatura.getId(), e.getMessage());
            return Resultado.FALHOU;
        }
    }
}
