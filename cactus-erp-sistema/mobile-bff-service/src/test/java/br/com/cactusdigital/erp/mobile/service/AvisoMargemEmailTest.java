package br.com.cactusdigital.erp.mobile.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class AvisoMargemEmailTest {

    @Test
    void enviaSoParaOsDestinatariosDaEmpresa() throws Exception {
        try (ServerSocket servidor = new ServerSocket(0)) {
            List<String> linhas = new ArrayList<>();
            CompletableFuture<Void> fim = CompletableFuture.runAsync(() -> {
                try (Socket c = servidor.accept()) {
                    var in = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8));
                    var out = c.getOutputStream();
                    out.write("220 falso\r\n".getBytes());
                    boolean dados = false;
                    String l;
                    while ((l = in.readLine()) != null && !l.equals("QUIT")) {
                        linhas.add(l);
                        if (dados && !l.equals(".")) {
                            continue;
                        }
                        dados = l.equals("DATA");
                        out.write((dados ? "354 vai\r\n" : "250 ok\r\n").getBytes());
                    }
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            });
            var aviso = aviso("127.0.0.1", servidor.getLocalPort(), "1:dono@exemplo.com;2:outro@exemplo.com");

            aviso.avisar(3L, List.of("Bolo")); // empresa sem destinatário: não conecta
            aviso.avisar(1L, List.of("Pão · Balcão"));
            fim.get(5, TimeUnit.SECONDS);

            assertThat(linhas).contains("RCPT TO:<dono@exemplo.com>").doesNotContain("RCPT TO:<outro@exemplo.com>");
            int inicio = linhas.indexOf("Content-Transfer-Encoding: base64") + 2;
            String corpo = new String(Base64.getMimeDecoder()
                    .decode(String.join("", linhas.subList(inicio, linhas.indexOf(".")))), StandardCharsets.UTF_8);
            assertThat(corpo).contains("- Pão · Balcão").doesNotContain("R$");
        }
    }

    @Test
    void desligadoSemHostEConfiguracaoErradaNaoSobe() {
        aviso("", 1, "1:a@exemplo.com").avisar(1L, List.of("Pão"));
        assertThatThrownBy(() -> aviso("", 1, "a@exemplo.com")).isInstanceOf(IllegalStateException.class);
    }

    private static AvisoMargemEmail aviso(String host, int porta, String destinatarios) {
        return new AvisoMargemEmail(host, porta, "NONE", "", "", "erp@exemplo.com", destinatarios);
    }
}
