package br.com.cactusdigital.erp.loja.notificacao;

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
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.test.util.ReflectionTestUtils;

class EmailTest {

    private static final EmailHtml.Marca MARCA = new EmailHtml.Marca("Loja <Teste>", "#7C3AED", "https://loja.exemplo.com");

    @Test
    void htmlEscapaDadosEConstroiLayoutResponsivo() {
        String html = EmailHtml.novo(MARCA, "Pedido #1", "pré-visualização")
                .paragrafo("Olá <script>alert(1)</script>")
                .itens(List.of(new EmailHtml.Item("Camiseta \"P\"", "2", "R$ 100,00")))
                .resumo(List.of(new EmailHtml.LinhaResumo("Total", "R$ 100,00", true)))
                .codigo("PIX", "000201...6304ABCD")
                .botao("https://loja.exemplo.com/meus-pedidos", "Ver pedido")
                .construir();
        assertThat(html).startsWith("<!DOCTYPE html>").contains("lang=\"pt-BR\"").contains("max-width:620px")
                .contains("background:#7C3AED").contains("Loja &lt;Teste&gt;").contains("&lt;script&gt;")
                .doesNotContain("<script>").contains("Camiseta &quot;P&quot;").contains("href=\"https://loja.exemplo.com/meus-pedidos\"");
        assertThat(EmailHtml.ehHtml(html)).isTrue();
        String texto = EmailHtml.paraTexto(html);
        assertThat(texto).contains("Pedido #1").contains("Camiseta \"P\"").contains("R$ 100,00").doesNotContain("<td").doesNotContain("<p ");
    }

    @Test
    void corInvalidaCaiNoPadrao() {
        String html = EmailHtml.novo(new EmailHtml.Marca("L", "red;}</style>", "u"), "t", "p").construir();
        assertThat(html).contains("background:#0F766E").doesNotContain("</style>red");
    }

    /** Servidor SMTP de mentira: registra os comandos e a mensagem recebida. */
    @Test
    void smtpFalaOProtocoloEEnviaMultipartUtf8() throws Exception {
        try (ServerSocket servidor = new ServerSocket(0)) {
            List<String> comandos = new ArrayList<>();
            StringBuilder dados = new StringBuilder();
            CompletableFuture<Void> fim = CompletableFuture.runAsync(() -> {
                try (Socket c = servidor.accept()) {
                    BufferedReader in = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8));
                    var out = c.getOutputStream();
                    out.write("220 fake ESMTP\r\n".getBytes());
                    String l;
                    boolean emDados = false;
                    while ((l = in.readLine()) != null) {
                        if (emDados) {
                            if (l.equals(".")) {
                                emDados = false;
                                out.write("250 queued\r\n".getBytes());
                            } else {
                                dados.append(l).append('\n');
                            }
                            continue;
                        }
                        comandos.add(l);
                        if (l.startsWith("EHLO")) {
                            out.write("250-fake\r\n250 AUTH LOGIN\r\n".getBytes());
                        } else if (l.equals("AUTH LOGIN")) {
                            out.write("334 VXNlcm5hbWU6\r\n".getBytes());
                        } else if (l.equals(Base64.getEncoder().encodeToString("usuario".getBytes()))) {
                            out.write("334 UGFzc3dvcmQ6\r\n".getBytes());
                        } else if (l.equals(Base64.getEncoder().encodeToString("segredo".getBytes()))) {
                            out.write("235 ok\r\n".getBytes());
                        } else if (l.equals("DATA")) {
                            emDados = true;
                            out.write("354 go\r\n".getBytes());
                        } else if (l.equals("QUIT")) {
                            break;
                        } else {
                            out.write("250 ok\r\n".getBytes());
                        }
                        out.flush();
                    }
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            });
            SmtpEnviadorEmail smtp = new SmtpEnviadorEmail();
            ReflectionTestUtils.setField(smtp, "host", "127.0.0.1");
            ReflectionTestUtils.setField(smtp, "porta", servidor.getLocalPort());
            ReflectionTestUtils.setField(smtp, "seguranca", "NONE");
            ReflectionTestUtils.setField(smtp, "usuario", "usuario");
            ReflectionTestUtils.setField(smtp, "senha", "segredo");
            ReflectionTestUtils.setField(smtp, "remetente", "loja@exemplo.com");
            ReflectionTestUtils.setField(smtp, "nomeRemetente", "Loja Ação");
            String html = EmailHtml.novo(MARCA, "Pagamento confirmado", "x").paragrafo("Obrigado, João!").construir();
            smtp.enviar("cliente@exemplo.com", "Pagamento confirmado — pedido #7", html);
            fim.get(5, java.util.concurrent.TimeUnit.SECONDS);

            assertThat(comandos).contains("AUTH LOGIN", "MAIL FROM:<loja@exemplo.com>", "RCPT TO:<cliente@exemplo.com>", "DATA", "QUIT");
            String msg = dados.toString();
            assertThat(msg).contains("To: cliente@exemplo.com").contains("MIME-Version: 1.0")
                    .contains("multipart/alternative").contains("text/plain; charset=UTF-8").contains("text/html; charset=UTF-8");
            String assuntoB64 = msg.lines().filter(x -> x.startsWith("Subject: =?UTF-8?B?")).findFirst().orElseThrow()
                    .replace("Subject: =?UTF-8?B?", "").replace("?=", "");
            assertThat(new String(Base64.getDecoder().decode(assuntoB64), StandardCharsets.UTF_8)).isEqualTo("Pagamento confirmado — pedido #7");
            // a parte HTML decodificada traz o texto com acento
            String htmlParte = msg.substring(msg.indexOf("text/html"));
            String b64 = htmlParte.substring(htmlParte.indexOf("\n\n") + 2, htmlParte.indexOf("--=_cactus", 10)).replaceAll("\\s", "");
            assertThat(new String(Base64.getDecoder().decode(b64), StandardCharsets.UTF_8)).contains("Obrigado, Jo&atilde;o!");
        }
    }

    @Test
    void recusaDoServidorViraExcecaoParaOutboxTentarDeNovo() throws Exception {
        try (ServerSocket servidor = new ServerSocket(0)) {
            CompletableFuture<Void> fim = CompletableFuture.runAsync(() -> {
                try (Socket c = servidor.accept()) {
                    c.getOutputStream().write("421 indisponivel\r\n".getBytes());
                    c.getOutputStream().flush();
                    c.getInputStream().read();
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            });
            SmtpEnviadorEmail smtp = smtp(servidor.getLocalPort());
            assertThatThrownBy(() -> smtp.enviar("a@exemplo.com", "oi", "corpo"))
                    .isInstanceOf(IllegalStateException.class).hasMessageContaining("421");
            fim.get(5, java.util.concurrent.TimeUnit.SECONDS);
        }
    }

    @Test
    void envioSoLigaComHostPreenchido() {
        var contexto = new ApplicationContextRunner().withUserConfiguration(SmtpEnviadorEmail.class);
        contexto.run(c -> assertThat(c).doesNotHaveBean(SmtpEnviadorEmail.class));
        contexto.withPropertyValues("cactus.loja.email.smtp.host=")
                .run(c -> assertThat(c).doesNotHaveBean(SmtpEnviadorEmail.class));
        contexto.withPropertyValues("cactus.loja.email.smtp.host=smtp.exemplo.invalid")
                .run(c -> assertThat(c).hasSingleBean(SmtpEnviadorEmail.class));
        contexto.withPropertyValues("cactus.loja.email.smtp.host=smtp.exemplo.invalid", "cactus.loja.email.smtp.security=TLS")
                .run(c -> assertThat(c).hasFailed());
        contexto.withPropertyValues("cactus.loja.email.smtp.host=smtp.exemplo.invalid", "cactus.loja.email.smtp.security=NONE",
                        "cactus.loja.email.smtp.user=u")
                .run(c -> assertThat(c).hasFailed());
    }

    private static SmtpEnviadorEmail smtp(int porta) {
        SmtpEnviadorEmail smtp = new SmtpEnviadorEmail();
        ReflectionTestUtils.setField(smtp, "host", "127.0.0.1");
        ReflectionTestUtils.setField(smtp, "porta", porta);
        ReflectionTestUtils.setField(smtp, "seguranca", "NONE");
        ReflectionTestUtils.setField(smtp, "usuario", "");
        ReflectionTestUtils.setField(smtp, "senha", "");
        ReflectionTestUtils.setField(smtp, "remetente", "loja@exemplo.com");
        ReflectionTestUtils.setField(smtp, "nomeRemetente", "");
        return smtp;
    }

    @Test
    void recusaInjecaoDeCabecalho() {
        SmtpEnviadorEmail smtp = new SmtpEnviadorEmail();
        assertThatThrownBy(() -> smtp.enviar("a@b.com\r\nBcc: x@y.com", "oi", "corpo")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> smtp.enviar("a@b.com", "oi\nBcc: x", "corpo")).isInstanceOf(IllegalArgumentException.class);
    }
}
