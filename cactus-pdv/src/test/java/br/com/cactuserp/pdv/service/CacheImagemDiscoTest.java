package br.com.cactuserp.pdv.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CacheImagemDiscoTest {

    @TempDir
    Path pasta;

    HttpServer servidor;
    final AtomicInteger acessos = new AtomicInteger();
    volatile int status = 200;
    volatile byte[] corpo = {1, 2, 3, 4};

    @BeforeEach
    void subir() throws Exception {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/foto.jpg", troca -> {
            acessos.incrementAndGet();
            byte[] resposta = status == 200 ? corpo : new byte[0];
            troca.sendResponseHeaders(status, status == 200 ? resposta.length : -1);
            if (status == 200) {
                troca.getResponseBody().write(resposta);
            }
            troca.close();
        });
        servidor.start();
    }

    @AfterEach
    void parar() {
        servidor.stop(0);
    }

    private String url() {
        return "http://127.0.0.1:" + servidor.getAddress().getPort() + "/foto.jpg";
    }

    @Test
    void baixaUmaVezELeDoDiscoDaSegundaEmDiante() throws Exception {
        var cache = new CacheImagemDisco(pasta);

        Path primeira = cache.arquivo(url()).orElseThrow();
        Path segunda = cache.arquivo(url()).orElseThrow();

        assertEquals(primeira, segunda);
        assertEquals(1, acessos.get());
        assertEquals(4, Files.size(primeira));
    }

    @Test
    void comAInternetForaContinuaMostrandoAFotoJaGuardada() {
        var cache = new CacheImagemDisco(pasta);
        cache.arquivo(url()).orElseThrow();
        servidor.stop(0);

        assertTrue(cache.arquivo(url()).isPresent());
    }

    @Test
    void falhaNoDownloadNaoDeixaLixoNemFotoPelaMetade() throws Exception {
        status = 404;
        var cache = new CacheImagemDisco(pasta);

        assertTrue(cache.arquivo(url()).isEmpty());
        try (var arquivos = Files.list(pasta)) {
            assertEquals(0, arquivos.count());
        }
    }

    @Test
    void urlNovaDoErpBaixaAFotoNovaSemInvalidarNada() {
        assertNotEquals(CacheImagemDisco.nome("http://x/a.jpg"), CacheImagemDisco.nome("http://x/b.jpg"));
    }

    @Test
    void fotoMaiorQueOLimiteERecusada() {
        corpo = new byte[(int) CacheImagemDisco.LIMITE_BYTES + 10];
        var cache = new CacheImagemDisco(pasta);

        assertTrue(cache.arquivo(url()).isEmpty());
    }
}
