package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.net.DestinoExterno;
import br.com.cactusdigital.erp.common.net.HttpsFixoNoIp;
import java.io.IOException;
import java.net.InetAddress;
import java.net.URI;
import java.time.Duration;
import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

/**
 * Baixa a foto de uma URL guardada no cadastro do ERP. A URL é dado digitado por usuário, então o servidor só a
 * acessa com cuidado (SSRF): só {@code https} na porta 443, host que resolve apenas para endereço público (nada de
 * loopback, rede privada, link-local, metadata de nuvem), sem seguir redirecionamento, com prazo e tamanho máximo.
 * A conexão é feita direto no IP já validado (o DNS é consultado uma vez só), com SNI e {@code Host} do nome original,
 * o que impede DNS rebinding. Com o profile {@code prod}, {@code hosts-imagem-permitidos} é obrigatório: vazio, nada
 * é baixado. Falha devolve vazio: a foto é acessória, nunca derruba a importação.
 */
@Slf4j
@Component
public class BaixadorImagemExterna {

    static final long TAMANHO_MAXIMO = ImagemProdutoService.TAMANHO_MAXIMO;

    private final Set<String> hostsPermitidos;
    private final boolean listaObrigatoria;
    private final Function<String, InetAddress[]> resolvedor;
    private final HttpsFixoNoIp.Transporte transporte;

    @Autowired
    public BaixadorImagemExterna(@Value("${cactus.loja.importacao.hosts-imagem-permitidos:}") String hostsPermitidos, Environment ambiente) {
        this(hostsPermitidos, ambiente.acceptsProfiles(Profiles.of("prod")), DestinoExterno.resolvedorDns(), HttpsFixoNoIp.tls());
    }

    BaixadorImagemExterna(String hostsPermitidos) {
        this(hostsPermitidos, false, DestinoExterno.resolvedorDns(), HttpsFixoNoIp.tls());
    }

    BaixadorImagemExterna(String hostsPermitidos, boolean listaObrigatoria, Function<String, InetAddress[]> resolvedor,
            HttpsFixoNoIp.Transporte transporte) {
        this.hostsPermitidos = Arrays.stream(hostsPermitidos.split(","))
                .map(String::trim).filter(h -> !h.isEmpty()).map(String::toLowerCase).collect(Collectors.toSet());
        this.listaObrigatoria = listaObrigatoria;
        this.resolvedor = resolvedor;
        this.transporte = transporte;
        if (listaObrigatoria && this.hostsPermitidos.isEmpty()) {
            log.warn("Perfil prod sem cactus.loja.importacao.hosts-imagem-permitidos: fotos do ERP não serão baixadas.");
        }
    }

    public Optional<byte[]> baixar(String url) {
        try {
            URI uri = URI.create(url == null ? "" : url.trim());
            Optional<DestinoExterno.Validado> destino = validar(uri);
            if (destino.isEmpty()) {
                log.warn("Foto do ERP ignorada (URL não permitida): {}", uri.getHost());
                return Optional.empty();
            }
            DestinoExterno.Validado d = destino.get();
            HttpsFixoNoIp.Resposta resposta = HttpsFixoNoIp.obter(transporte, d.host(), d.porta(), d.caminhoEQuery(), d.ip(),
                    Duration.ofSeconds(10), TAMANHO_MAXIMO, Map.of());
            if (resposta.status() != 200) {
                log.warn("Foto do ERP ignorada: {} respondeu {}", uri.getHost(), resposta.status());
                return Optional.empty();
            }
            if (resposta.excedeuLimite()) {
                log.warn("Foto do ERP ignorada: maior que {} bytes", TAMANHO_MAXIMO);
                return Optional.empty();
            }
            return Optional.of(resposta.corpo());
        } catch (IOException | RuntimeException e) {
            log.warn("Foto do ERP não baixada: {}", e.getMessage());
            return Optional.empty();
        }
    }

    boolean aceita(URI uri) throws IOException {
        return validar(uri).isPresent();
    }

    private Optional<DestinoExterno.Validado> validar(URI uri) {
        if (listaObrigatoria && hostsPermitidos.isEmpty()) {
            return Optional.empty();
        }
        return DestinoExterno.validar(uri, hostsPermitidos, resolvedor);
    }
}
