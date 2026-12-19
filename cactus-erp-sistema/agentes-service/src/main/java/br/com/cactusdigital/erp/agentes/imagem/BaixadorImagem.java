package br.com.cactusdigital.erp.agentes.imagem;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Baixa a foto de uma URL externa com as defesas que um agente que "segue links" precisa: só https, nunca endereço
 * interno (SSRF), sem redirecionar para fora das regras, tempo e tamanho limitados.
 */
@Component
public class BaixadorImagem {

    private static final Logger log = LoggerFactory.getLogger(BaixadorImagem.class);
    static final int TAMANHO_MAXIMO = 5 * 1024 * 1024;

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(8)).followRedirects(HttpClient.Redirect.NEVER).build();

    public Optional<byte[]> baixar(String url) {
        try {
            URI atual = URI.create(url);
            for (int salto = 0; salto < 3; salto++) {
                if (!destinoPermitido(atual)) {
                    log.info("Destino de imagem recusado: {}", atual.getHost());
                    return Optional.empty();
                }
                HttpResponse<InputStream> resposta = http.send(HttpRequest.newBuilder(atual).timeout(Duration.ofSeconds(15))
                        .header("User-Agent", "CactusERP-Agentes/1.0").GET().build(), HttpResponse.BodyHandlers.ofInputStream());
                int status = resposta.statusCode();
                if (status >= 300 && status < 400) {
                    String destino = resposta.headers().firstValue("Location").orElse(null);
                    resposta.body().close();
                    if (destino == null) {
                        return Optional.empty();
                    }
                    atual = atual.resolve(destino);
                    continue;
                }
                if (status != 200) {
                    resposta.body().close();
                    return Optional.empty();
                }
                String tipo = resposta.headers().firstValue("Content-Type").orElse("");
                if (!tipo.toLowerCase().startsWith("image/")) {
                    resposta.body().close();
                    return Optional.empty();
                }
                try (InputStream in = resposta.body()) {
                    byte[] bytes = in.readNBytes(TAMANHO_MAXIMO + 1);
                    return bytes.length > TAMANHO_MAXIMO || bytes.length == 0 ? Optional.empty() : Optional.of(bytes);
                }
            }
            return Optional.empty();
        } catch (IOException | RuntimeException e) {
            log.info("Falha ao baixar imagem: {}", e.getMessage());
            return Optional.empty();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        }
    }

    static boolean destinoPermitido(URI uri) {
        if (uri.getScheme() == null || !uri.getScheme().equalsIgnoreCase("https") || uri.getHost() == null) {
            return false;
        }
        try {
            for (InetAddress endereco : InetAddress.getAllByName(uri.getHost())) {
                if (endereco.isAnyLocalAddress() || endereco.isLoopbackAddress() || endereco.isLinkLocalAddress()
                        || endereco.isSiteLocalAddress() || endereco.isMulticastAddress()) {
                    return false;
                }
            }
            return true;
        } catch (IOException e) {
            return false;
        }
    }
}
