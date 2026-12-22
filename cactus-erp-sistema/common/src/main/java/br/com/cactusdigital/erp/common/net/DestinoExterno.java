package br.com.cactusdigital.erp.common.net;

import java.io.IOException;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.util.Collection;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Function;

/**
 * Regras de SSRF para URL digitada por usuário ou lida da web: só https na porta 443, sem credencial, host (se houver
 * lista) permitido e que resolva só para endereço público. Devolve o IP já validado para a conexão usá-lo direto.
 */
public final class DestinoExterno {

    public record Validado(String host, int porta, String caminhoEQuery, InetAddress ip) {}

    private DestinoExterno() {}

    public static Function<String, InetAddress[]> resolvedorDns() {
        return nome -> {
            try {
                return InetAddress.getAllByName(nome);
            } catch (IOException e) {
                return new InetAddress[0];
            }
        };
    }

    /** Valida e escolhe o IP; vazio se qualquer regra falhar (um único endereço não público já recusa o host). */
    public static Optional<Validado> validar(URI uri, Collection<String> hostsPermitidos, Function<String, InetAddress[]> resolvedor) {
        if (uri.getScheme() == null || !"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null) {
            return Optional.empty();
        }
        int porta = uri.getPort() < 0 ? 443 : uri.getPort();
        if (porta != 443) {
            return Optional.empty();
        }
        if (!hostsPermitidos.isEmpty() && !hostsPermitidos.contains(uri.getHost().toLowerCase(Locale.ROOT))) {
            return Optional.empty();
        }
        InetAddress[] enderecos = resolvedor.apply(uri.getHost());
        if (enderecos == null || enderecos.length == 0) {
            return Optional.empty();
        }
        for (InetAddress e : enderecos) {
            if (!publico(e)) {
                return Optional.empty();
            }
        }
        String caminho = uri.getRawPath() == null || uri.getRawPath().isEmpty() ? "/" : uri.getRawPath();
        if (uri.getRawQuery() != null) {
            caminho += "?" + uri.getRawQuery();
        }
        return Optional.of(new Validado(uri.getHost(), porta, caminho, enderecos[0]));
    }

    public static boolean publico(InetAddress a) {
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
