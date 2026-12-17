package br.com.cactusdigital.erp.loja.service;

import java.io.IOException;
import java.io.InputStream;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Arrays;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Baixa a foto de uma URL guardada no cadastro do ERP. A URL é dado digitado por usuário, então o servidor só a
 * acessa com cuidado (SSRF): só {@code https}, host que resolve apenas para endereço público (nada de loopback,
 * rede privada, link-local, metadata de nuvem), sem seguir redirecionamento, com prazo e tamanho máximo. Falha
 * devolve vazio: a foto é acessória, nunca derruba a importação.
 *
 * <p>Limite conhecido: o endereço é conferido antes da conexão, não fixado nela (a API HTTP do JDK não permite);
 * quem controla o DNS do host poderia trocar a resposta entre os dois momentos. {@code hosts-imagem-permitidos}
 * (lista separada por vírgula) fecha esse furo para quem quiser: só esses hosts são aceitos.
 */
@Slf4j
@Component
public class BaixadorImagemExterna {

    static final long TAMANHO_MAXIMO = ImagemProdutoService.TAMANHO_MAXIMO;

    private final Set<String> hostsPermitidos;
    private final HttpClient http = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    public BaixadorImagemExterna(@Value("${cactus.loja.importacao.hosts-imagem-permitidos:}") String hostsPermitidos) {
        this.hostsPermitidos = Arrays.stream(hostsPermitidos.split(","))
                .map(String::trim).filter(h -> !h.isEmpty()).map(String::toLowerCase).collect(Collectors.toSet());
    }

    public Optional<byte[]> baixar(String url) {
        try {
            URI uri = URI.create(url == null ? "" : url.trim());
            if (!aceita(uri)) {
                log.warn("Foto do ERP ignorada (URL não permitida): {}", uri.getHost());
                return Optional.empty();
            }
            HttpResponse<InputStream> resposta = http.send(
                    HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(10)).GET().build(),
                    HttpResponse.BodyHandlers.ofInputStream());
            try (InputStream corpo = resposta.body()) {
                if (resposta.statusCode() != 200) {
                    log.warn("Foto do ERP ignorada: {} respondeu {}", uri.getHost(), resposta.statusCode());
                    return Optional.empty();
                }
                byte[] bytes = corpo.readNBytes((int) TAMANHO_MAXIMO + 1);
                if (bytes.length > TAMANHO_MAXIMO) {
                    log.warn("Foto do ERP ignorada: maior que {} bytes", TAMANHO_MAXIMO);
                    return Optional.empty();
                }
                return Optional.of(bytes);
            }
        } catch (IOException | RuntimeException e) {
            log.warn("Foto do ERP não baixada: {}", e.getMessage());
            return Optional.empty();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        }
    }

    boolean aceita(URI uri) throws IOException {
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null) {
            return false;
        }
        if (!hostsPermitidos.isEmpty() && !hostsPermitidos.contains(uri.getHost().toLowerCase())) {
            return false;
        }
        for (InetAddress endereco : InetAddress.getAllByName(uri.getHost())) {
            if (!publico(endereco)) {
                return false;
            }
        }
        return true;
    }

    static boolean publico(InetAddress a) {
        if (a.isAnyLocalAddress() || a.isLoopbackAddress() || a.isLinkLocalAddress() || a.isSiteLocalAddress() || a.isMulticastAddress()) {
            return false;
        }
        byte[] b = a.getAddress();
        if (a instanceof Inet4Address) {
            int primeiro = b[0] & 0xff;
            int segundo = b[1] & 0xff;
            return !(primeiro == 0 || (primeiro == 100 && segundo >= 64 && segundo <= 127) // CGNAT
                    || (primeiro == 192 && segundo == 0) || (primeiro == 198 && (segundo == 18 || segundo == 19)) || primeiro >= 224);
        }
        if (a instanceof Inet6Address) {
            return (b[0] & 0xfe) != 0xfc; // fc00::/7 (ULA)
        }
        return true;
    }
}
