package br.com.cactusdigital.erp.common.email;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/**
 * Cliente SMTP mínimo, sem dependência extra: STARTTLS ou SSL implícito, AUTH LOGIN, mensagem em UTF-8/base64
 * ({@code multipart/alternative} quando há HTML). Falha lança exceção.
 *
 * @param seguranca STARTTLS (587), SSL (465, TLS implícito) ou NONE (só para servidor de teste local)
 */
public record SmtpCliente(String host, int porta, String seguranca, String usuario, String senha, String remetente,
        String nomeRemetente) {

    private static final int TIMEOUT_MS = 15_000;
    private static final Set<String> MODOS = Set.of("STARTTLS", "SSL", "NONE");

    /** Para chamar na subida: configuração errada derruba o serviço em vez de enviar sem TLS. */
    public void validar() {
        if (!MODOS.contains(seguranca.toUpperCase(Locale.ROOT))) {
            throw new IllegalStateException("SMTP: security deve ser STARTTLS, SSL ou NONE");
        }
        if (remetente.isBlank() || remetente.indexOf('\r') >= 0 || remetente.indexOf('\n') >= 0) {
            throw new IllegalStateException("SMTP: remetente (from) é obrigatório quando o host está configurado");
        }
        if ("NONE".equalsIgnoreCase(seguranca) && !usuario.isBlank() && !ehLocal(host)) {
            throw new IllegalStateException("SMTP com usuário exige STARTTLS ou SSL (a senha iria em texto puro)");
        }
    }

    private static boolean ehLocal(String host) {
        return host.equalsIgnoreCase("localhost") || host.equals("127.0.0.1") || host.equals("::1");
    }

    /** {@code html}, {@code nomeDaLoja} e {@code responderPara} aceitam {@code null}. */
    public void enviar(String destinatario, String assunto, String texto, String html, String nomeDaLoja,
            String responderPara) {
        if (responderPara != null) {
            semQuebraDeLinha(responderPara);
        }
        semQuebraDeLinha(destinatario);
        semQuebraDeLinha(assunto);
        try (Socket base = abrir()) {
            Socket s = base;
            BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
            OutputStream out = s.getOutputStream();
            esperar(in, 220);
            comando(out, in, "EHLO cactus-erp", 250);
            if ("STARTTLS".equalsIgnoreCase(seguranca)) {
                comando(out, in, "STARTTLS", 220);
                SSLSocket tls = (SSLSocket) ((SSLSocketFactory) SSLSocketFactory.getDefault()).createSocket(s, host, porta, true);
                conferirCertificado(tls);
                tls.startHandshake();
                s = tls;
                in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
                out = s.getOutputStream();
                comando(out, in, "EHLO cactus-erp", 250);
            }
            if (!usuario.isBlank()) {
                comando(out, in, "AUTH LOGIN", 334);
                comando(out, in, b64(usuario), 334);
                comando(out, in, b64(senha), 235);
            }
            comando(out, in, "MAIL FROM:<" + remetente + ">", 250);
            comando(out, in, "RCPT TO:<" + destinatario + ">", 250);
            comando(out, in, "DATA", 354);
            escrever(out, mensagem(destinatario, assunto, texto, html, nomeDaLoja, responderPara) + "\r\n.");
            esperar(in, 250);
            escrever(out, "QUIT");
        } catch (IOException e) {
            throw new IllegalStateException("Falha no envio SMTP: " + e.getMessage(), e);
        }
    }

    private String mensagem(String destinatario, String assunto, String texto, String html, String nomeDaLoja, String responderPara) {
        String limite = "=_cactus_" + UUID.randomUUID().toString().replace("-", "");
        StringBuilder m = new StringBuilder();
        String nome = nomeDaLoja == null || nomeDaLoja.isBlank() ? nomeRemetente : nomeDaLoja;
        String de = nome.isBlank() ? remetente : "=?UTF-8?B?" + b64(nome) + "?= <" + remetente + ">";
        if (responderPara != null) {
            m.append("Reply-To: ").append(responderPara).append("\r\n");
        }
        m.append("From: ").append(de).append("\r\n")
                .append("To: ").append(destinatario).append("\r\n")
                .append("Subject: =?UTF-8?B?").append(b64(assunto)).append("?=\r\n")
                .append("Date: ").append(DateTimeFormatter.RFC_1123_DATE_TIME.withLocale(Locale.ENGLISH).format(ZonedDateTime.now())).append("\r\n")
                .append("Message-ID: <").append(UUID.randomUUID()).append('@').append(dominioDe(remetente)).append(">\r\n")
                .append("MIME-Version: 1.0\r\n");
        if (html == null) {
            m.append("Content-Type: text/plain; charset=UTF-8\r\nContent-Transfer-Encoding: base64\r\n\r\n").append(b64Mime(texto));
        } else {
            m.append("Content-Type: multipart/alternative; boundary=\"").append(limite).append("\"\r\n\r\n")
                    .append("--").append(limite).append("\r\nContent-Type: text/plain; charset=UTF-8\r\nContent-Transfer-Encoding: base64\r\n\r\n")
                    .append(b64Mime(texto)).append("\r\n")
                    .append("--").append(limite).append("\r\nContent-Type: text/html; charset=UTF-8\r\nContent-Transfer-Encoding: base64\r\n\r\n")
                    .append(b64Mime(html)).append("\r\n--").append(limite).append("--");
        }
        return m.toString();
    }

    private Socket abrir() throws IOException {
        Socket s;
        if ("SSL".equalsIgnoreCase(seguranca)) {
            s = SSLSocketFactory.getDefault().createSocket();
            conferirCertificado((SSLSocket) s);
        } else {
            s = new Socket();
        }
        s.connect(new InetSocketAddress(host, porta), TIMEOUT_MS);
        s.setSoTimeout(TIMEOUT_MS);
        return s;
    }

    /** Sem isto o socket TLS aceita certificado válido de qualquer outro nome (homem no meio). */
    private static void conferirCertificado(SSLSocket socket) {
        SSLParameters parametros = socket.getSSLParameters();
        parametros.setEndpointIdentificationAlgorithm("HTTPS");
        socket.setSSLParameters(parametros);
    }

    private void comando(OutputStream out, BufferedReader in, String linha, int esperado) throws IOException {
        escrever(out, linha);
        esperar(in, esperado);
    }

    private void escrever(OutputStream out, String linha) throws IOException {
        out.write((linha + "\r\n").getBytes(StandardCharsets.UTF_8));
        out.flush();
    }

    /** Lê a resposta (inclusive linhas de continuação {@code 250-}) e confere o código. */
    private void esperar(BufferedReader in, int esperado) throws IOException {
        String linha;
        do {
            linha = in.readLine();
            if (linha == null) {
                throw new IOException("Conexão encerrada pelo servidor SMTP");
            }
        } while (linha.length() > 3 && linha.charAt(3) == '-');
        if (!linha.startsWith(String.valueOf(esperado))) {
            throw new IOException("SMTP respondeu \"" + linha + "\" (esperado " + esperado + ")");
        }
    }

    private static String b64(String t) {
        return Base64.getEncoder().encodeToString(t.getBytes(StandardCharsets.UTF_8));
    }

    private static String b64Mime(String t) {
        return Base64.getMimeEncoder(76, "\r\n".getBytes(StandardCharsets.US_ASCII)).encodeToString(t.getBytes(StandardCharsets.UTF_8));
    }

    private static String dominioDe(String email) {
        int i = email.indexOf('@');
        return i < 0 ? "localhost" : email.substring(i + 1);
    }

    /** Impede injeção de cabeçalhos (CR/LF) em destinatário e assunto. */
    private static void semQuebraDeLinha(String t) {
        if (t == null || t.indexOf('\r') >= 0 || t.indexOf('\n') >= 0) {
            throw new IllegalArgumentException("Cabeçalho de e-mail inválido");
        }
    }
}
