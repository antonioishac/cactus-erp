package br.com.cactusdigital.erp.agentes.imagem;

import br.com.cactusdigital.erp.common.net.DestinoExterno;
import br.com.cactusdigital.erp.common.net.HttpsFixoNoIp;
import java.io.IOException;
import java.net.InetAddress;
import java.net.URI;
import java.time.Duration;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

/**
 * Baixa a foto de uma URL externa com as defesas que um agente que "segue links" precisa: só https na porta 443,
 * nunca endereço interno (SSRF), cada salto de redirecionamento revalidado, tempo e tamanho limitados. A conexão vai
 * direto ao IP já validado (DNS consultado uma vez por salto), com SNI e {@code Host} do nome original: sem DNS
 * rebinding. Com o profile {@code prod}, {@code cactus.agentes.imagem.hosts-permitidos} é obrigatório: vazio, nada é
 * baixado.
 */
@Component
public class BaixadorImagem {

    private static final Logger log = LoggerFactory.getLogger(BaixadorImagem.class);
    static final int TAMANHO_MAXIMO = 5 * 1024 * 1024;

    private final Set<String> hostsPermitidos;
    private final boolean listaObrigatoria;
    private final Function<String, InetAddress[]> resolvedor;
    private final HttpsFixoNoIp.Transporte transporte;

    @Autowired
    public BaixadorImagem(@Value("${cactus.agentes.imagem.hosts-permitidos:}") String hostsPermitidos, Environment ambiente) {
        this(hostsPermitidos, ambiente.acceptsProfiles(Profiles.of("prod")), DestinoExterno.resolvedorDns(), HttpsFixoNoIp.tls());
    }

    BaixadorImagem(String hostsPermitidos, boolean listaObrigatoria, Function<String, InetAddress[]> resolvedor,
            HttpsFixoNoIp.Transporte transporte) {
        this.hostsPermitidos = Arrays.stream(hostsPermitidos.split(","))
                .map(String::trim).filter(h -> !h.isEmpty()).map(h -> h.toLowerCase(Locale.ROOT)).collect(Collectors.toSet());
        this.listaObrigatoria = listaObrigatoria;
        this.resolvedor = resolvedor;
        this.transporte = transporte;
        if (listaObrigatoria && this.hostsPermitidos.isEmpty()) {
            log.warn("Perfil prod sem cactus.agentes.imagem.hosts-permitidos: imagens externas não serão baixadas.");
        }
    }

    public Optional<byte[]> baixar(String url) {
        try {
            URI atual = URI.create(url);
            for (int salto = 0; salto < 3; salto++) {
                Optional<DestinoExterno.Validado> destino = validar(atual);
                if (destino.isEmpty()) {
                    log.info("Destino de imagem recusado: {}", atual.getHost());
                    return Optional.empty();
                }
                DestinoExterno.Validado d = destino.get();
                HttpsFixoNoIp.Resposta resposta = HttpsFixoNoIp.obter(transporte, d.host(), d.porta(), d.caminhoEQuery(), d.ip(),
                        Duration.ofSeconds(15), TAMANHO_MAXIMO, Map.of("User-Agent", "CactusERP-Agentes/1.0"));
                int status = resposta.status();
                if (status >= 300 && status < 400) {
                    String proximo = resposta.cabecalho("Location");
                    if (proximo == null) {
                        return Optional.empty();
                    }
                    atual = atual.resolve(proximo);
                    continue;
                }
                String tipo = resposta.cabecalho("Content-Type");
                if (status != 200 || tipo == null || !tipo.toLowerCase(Locale.ROOT).startsWith("image/")) {
                    return Optional.empty();
                }
                byte[] bytes = resposta.corpo();
                return resposta.excedeuLimite() || bytes.length == 0 ? Optional.empty() : Optional.of(bytes);
            }
            return Optional.empty();
        } catch (IOException | RuntimeException e) {
            log.info("Falha ao baixar imagem: {}", e.getMessage());
            return Optional.empty();
        }
    }

    boolean destinoPermitido(URI uri) {
        return validar(uri).isPresent();
    }

    private Optional<DestinoExterno.Validado> validar(URI uri) {
        if (listaObrigatoria && hostsPermitidos.isEmpty()) {
            return Optional.empty();
        }
        return DestinoExterno.validar(uri, hostsPermitidos, resolvedor);
    }
}
