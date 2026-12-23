package br.com.cactusdigital.erp.common.net;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.net.ssl.SNIHostName;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/**
 * GET HTTPS que conecta num IP já validado, sem nova resolução de DNS (fecha o DNS rebinding entre "conferir" e
 * "conectar"). O handshake usa o nome do host para SNI e para conferir o certificado; o cabeçalho {@code Host} também
 * leva o nome. Não segue redirecionamento (devolve o {@code Location}), pede {@code identity} e fecha a conexão.
 */
public final class HttpsFixoNoIp {

    public record Resposta(int status, Map<String, String> cabecalhos, byte[] corpo, boolean excedeuLimite) {
        public String cabecalho(String nome) {
            return cabecalhos.get(nome.toLowerCase(Locale.ROOT));
        }
    }

    /** Abre o socket TLS já conectado e com handshake feito; separado para os testes trocarem o transporte. */
    @FunctionalInterface
    public interface Transporte {
        Socket abrir(String host, int porta, InetAddress ip, int timeoutMs) throws IOException;
    }

    private static final int CABECALHO_MAXIMO = 16 * 1024;

    private HttpsFixoNoIp() {}

    public static Transporte tls() {
        return (host, porta, ip, timeoutMs) -> {
            Socket bruto = new Socket();
            try {
                bruto.connect(new InetSocketAddress(ip, porta), timeoutMs);
                bruto.setSoTimeout(timeoutMs);
                SSLSocket ssl = (SSLSocket) ((SSLSocketFactory) SSLSocketFactory.getDefault()).createSocket(bruto, host, porta, true);
                SSLParameters parametros = ssl.getSSLParameters();
                parametros.setEndpointIdentificationAlgorithm("HTTPS");
                if (!literalIp(host)) {
                    parametros.setServerNames(List.of(new SNIHostName(host)));
                }
                ssl.setSSLParameters(parametros);
                ssl.startHandshake();
                return ssl;
            } catch (IOException | RuntimeException e) {
                bruto.close();
                throw e;
            }
        };
    }

    public static Resposta obter(Transporte transporte, String host, int porta, String caminhoEQuery, InetAddress ip,
            Duration timeout, long limiteCorpo, Map<String, String> cabecalhosExtras) throws IOException {
        return enviar(transporte, "GET", host, porta, caminhoEQuery, ip, timeout, limiteCorpo, cabecalhosExtras, null);
    }

    /** POST de um corpo JSON no IP já validado (mesmas defesas do GET: sem redirecionamento, limite de corpo, fecha a conexão). */
    public static Resposta postarJson(Transporte transporte, String host, int porta, String caminhoEQuery, InetAddress ip,
            Duration timeout, long limiteCorpo, Map<String, String> cabecalhosExtras, byte[] corpoJson) throws IOException {
        Map<String, String> cabecalhos = new HashMap<>(cabecalhosExtras != null ? cabecalhosExtras : Map.of());
        cabecalhos.put("Content-Type", "application/json");
        return enviar(transporte, "POST", host, porta, caminhoEQuery, ip, timeout, limiteCorpo, cabecalhos, corpoJson);
    }

    private static Resposta enviar(Transporte transporte, String metodo, String host, int porta, String caminhoEQuery,
            InetAddress ip, Duration timeout, long limiteCorpo, Map<String, String> cabecalhosExtras, byte[] corpo)
            throws IOException {
        int timeoutMs = (int) timeout.toMillis();
        try (Socket socket = transporte.abrir(host, porta, ip, timeoutMs)) {
            socket.setSoTimeout(timeoutMs);
            StringBuilder pedido = new StringBuilder(metodo).append(' ')
                    .append(caminhoEQuery == null || caminhoEQuery.isEmpty() ? "/" : caminhoEQuery)
                    .append(" HTTP/1.1\r\nHost: ").append(host).append(porta == 443 ? "" : ":" + porta)
                    .append("\r\nAccept: */*\r\nAccept-Encoding: identity\r\nConnection: close\r\n");
            if (cabecalhosExtras != null) {
                cabecalhosExtras.forEach((k, v) -> pedido.append(k.replaceAll("[\\r\\n:]", "")).append(": ")
                        .append(v.replaceAll("[\\r\\n]", "")).append("\r\n"));
            }
            if (corpo != null) {
                pedido.append("Content-Length: ").append(corpo.length).append("\r\n");
            }
            pedido.append("\r\n");
            socket.getOutputStream().write(pedido.toString().getBytes(StandardCharsets.US_ASCII));
            if (corpo != null) {
                socket.getOutputStream().write(corpo);
            }
            socket.getOutputStream().flush();
            return ler(socket.getInputStream(), limiteCorpo);
        }
    }

    static Resposta ler(InputStream in, long limiteCorpo) throws IOException {
        String linhaStatus = linha(in, CABECALHO_MAXIMO);
        if (linhaStatus == null || !linhaStatus.startsWith("HTTP/1.")) {
            throw new IOException("Resposta HTTP inválida");
        }
        String[] partes = linhaStatus.split(" ", 3);
        int status;
        try {
            status = Integer.parseInt(partes[1].trim());
        } catch (RuntimeException e) {
            throw new IOException("Status HTTP inválido");
        }
        Map<String, String> cabecalhos = new HashMap<>();
        int total = linhaStatus.length();
        String l;
        while ((l = linha(in, CABECALHO_MAXIMO)) != null && !l.isEmpty()) {
            total += l.length();
            if (total > CABECALHO_MAXIMO) {
                throw new IOException("Cabeçalhos grandes demais");
            }
            int dp = l.indexOf(':');
            if (dp > 0) {
                cabecalhos.putIfAbsent(l.substring(0, dp).trim().toLowerCase(Locale.ROOT), l.substring(dp + 1).trim());
            }
        }
        if ((status >= 300 && status < 400) || status == 204) {
            return new Resposta(status, cabecalhos, new byte[0], false);
        }
        ByteArrayOutputStream corpo = new ByteArrayOutputStream();
        boolean excedeu;
        if (cabecalhos.getOrDefault("transfer-encoding", "").toLowerCase(Locale.ROOT).contains("chunked")) {
            excedeu = lerEmPedacos(in, corpo, limiteCorpo);
        } else {
            long declarado = -1;
            try {
                declarado = Long.parseLong(cabecalhos.getOrDefault("content-length", "-1"));
            } catch (NumberFormatException ignorado) {
                // sem tamanho válido: lê até fechar
            }
            if (declarado > limiteCorpo) {
                return new Resposta(status, cabecalhos, new byte[0], true);
            }
            excedeu = copiar(in, corpo, declarado >= 0 ? declarado : Long.MAX_VALUE, limiteCorpo);
        }
        return new Resposta(status, cabecalhos, excedeu ? new byte[0] : corpo.toByteArray(), excedeu);
    }

    private static boolean lerEmPedacos(InputStream in, ByteArrayOutputStream corpo, long limite) throws IOException {
        while (true) {
            String tam = linha(in, 256);
            if (tam == null) {
                throw new IOException("Corpo em pedaços truncado");
            }
            int pv = tam.indexOf(';');
            long n;
            try {
                n = Long.parseLong((pv >= 0 ? tam.substring(0, pv) : tam).trim(), 16);
            } catch (NumberFormatException e) {
                throw new IOException("Tamanho de pedaço inválido");
            }
            if (n == 0) {
                return false;
            }
            if (corpo.size() + n > limite || copiar(in, corpo, n, limite)) {
                return true;
            }
            linha(in, 8); // CRLF depois do pedaço
        }
    }

    /** Copia até {@code alvo} bytes (ou até fechar); {@code true} se passou do limite do corpo. */
    private static boolean copiar(InputStream in, ByteArrayOutputStream saida, long alvo, long limite) throws IOException {
        byte[] buffer = new byte[8192];
        long restante = alvo;
        while (restante > 0) {
            int lidos = in.read(buffer, 0, (int) Math.min(buffer.length, restante));
            if (lidos < 0) {
                if (alvo != Long.MAX_VALUE) {
                    throw new IOException("Corpo truncado");
                }
                break;
            }
            if (saida.size() + lidos > limite) {
                return true;
            }
            saida.write(buffer, 0, lidos);
            restante -= lidos;
        }
        return false;
    }

    private static String linha(InputStream in, int maximo) throws IOException {
        StringBuilder sb = new StringBuilder();
        int c;
        while ((c = in.read()) >= 0) {
            if (c == '\n') {
                int n = sb.length();
                if (n > 0 && sb.charAt(n - 1) == '\r') {
                    sb.setLength(n - 1);
                }
                return sb.toString();
            }
            if (sb.length() >= maximo) {
                throw new IOException("Linha grande demais");
            }
            sb.append((char) c);
        }
        return sb.length() == 0 ? null : sb.toString();
    }

    private static boolean literalIp(String host) {
        return host.indexOf(':') >= 0 || host.matches("\\d{1,3}(\\.\\d{1,3}){3}");
    }
}
