package br.com.cactuserp.pdv.service;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Guarda em disco as fotos de produto que o ERP entrega por URL. A foto é baixada uma vez e dali em diante o PDV a lê do
 * arquivo: abre rápido e continua mostrando a foto com a internet fora. O nome do arquivo é o hash da URL, então quando o
 * ERP troca a foto (URL nova) o PDV baixa a nova sem precisar de invalidação.
 */
public class CacheImagemDisco {

    private static final Logger log = LoggerFactory.getLogger(CacheImagemDisco.class);
    static final long LIMITE_BYTES = 5L * 1024 * 1024;

    private final Path pasta;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).followRedirects(HttpClient.Redirect.NORMAL).build();

    public CacheImagemDisco(Path pasta) {
        this.pasta = pasta;
    }

    /** Arquivo local da foto: o já guardado, ou baixado agora. Vazio se não há cópia e o download falhou (offline, 404...). */
    public Optional<Path> arquivo(String url) {
        Path destino = pasta.resolve(nome(url));
        if (Files.isRegularFile(destino)) {
            return Optional.of(destino);
        }
        return baixar(url, destino);
    }

    static String nome(String url) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(url.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash, 0, 16) + ".img";
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private Optional<Path> baixar(String url, Path destino) {
        Path temporario = null;
        try {
            Files.createDirectories(pasta);
            HttpRequest pedido = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(10)).GET().build();
            HttpResponse<InputStream> resposta = http.send(pedido, HttpResponse.BodyHandlers.ofInputStream());
            try (InputStream corpo = resposta.body()) {
                if (resposta.statusCode() != 200) {
                    return Optional.empty();
                }
                temporario = Files.createTempFile(pasta, "img", ".tmp");
                long copiados = copiarComLimite(corpo, temporario);
                if (copiados <= 0) {
                    Files.deleteIfExists(temporario);
                    return Optional.empty();
                }
            }
            // só aparece com o nome final depois de completa: nunca fica arquivo pela metade como se fosse foto válida
            Files.move(temporario, destino, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            return Optional.of(destino);
        } catch (IOException | RuntimeException e) {
            log.debug("Foto {} indisponível agora: {}", url, e.getMessage());
            apagar(temporario);
            return Optional.empty();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            apagar(temporario);
            return Optional.empty();
        }
    }

    private static long copiarComLimite(InputStream origem, Path destino) throws IOException {
        long total = 0;
        byte[] buffer = new byte[16 * 1024];
        try (var saida = Files.newOutputStream(destino)) {
            int lidos;
            while ((lidos = origem.read(buffer)) != -1) {
                total += lidos;
                if (total > LIMITE_BYTES) {
                    throw new IOException("Foto maior que o limite de " + LIMITE_BYTES + " bytes");
                }
                saida.write(buffer, 0, lidos);
            }
        }
        return total;
    }

    private static void apagar(Path arquivo) {
        if (arquivo != null) {
            try {
                Files.deleteIfExists(arquivo);
            } catch (IOException ignorado) {
                // arquivo temporário: a próxima limpeza da pasta resolve
            }
        }
    }
}
