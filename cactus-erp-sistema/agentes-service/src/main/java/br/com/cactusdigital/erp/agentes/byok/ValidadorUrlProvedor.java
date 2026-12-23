package br.com.cactusdigital.erp.agentes.byok;

import br.com.cactusdigital.erp.agentes.config.ByokProperties;
import br.com.cactusdigital.erp.agentes.exception.AgentesErrorCode;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.net.DestinoExterno;
import java.net.InetAddress;
import java.net.URI;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

/**
 * Defesa de SSRF da URL base digitada pela empresa (mesma regra do {@link DestinoExterno}: https, porta 443, sem
 * credencial na URL, host que resolve só para IP público). Em prod a lista de hosts permitidos é obrigatória; vazia,
 * nenhuma URL passa. Roda ao salvar e de novo a cada chamada ao provedor (o DNS pode mudar).
 */
@Component
public class ValidadorUrlProvedor {

    private final Set<String> hostsPermitidos;
    private final boolean listaObrigatoria;
    private final Function<String, InetAddress[]> resolvedor;

    @Autowired
    public ValidadorUrlProvedor(ByokProperties propriedades, Environment ambiente) {
        this(propriedades.hostsPermitidos(), ambiente.acceptsProfiles(Profiles.of("prod")), DestinoExterno.resolvedorDns());
    }

    public ValidadorUrlProvedor(String hostsPermitidos, boolean listaObrigatoria, Function<String, InetAddress[]> resolvedor) {
        this.hostsPermitidos = Arrays.stream(hostsPermitidos.split(","))
                .map(String::trim).filter(h -> !h.isEmpty()).map(h -> h.toLowerCase(Locale.ROOT)).collect(Collectors.toSet());
        this.listaObrigatoria = listaObrigatoria;
        this.resolvedor = resolvedor;
    }

    /** Valida e devolve o destino com o IP já escolhido; lança {@code URL_PROVEDOR_INVALIDA} se qualquer regra falhar. */
    public DestinoExterno.Validado validar(String url) {
        if (url == null || url.isBlank() || listaObrigatoria && hostsPermitidos.isEmpty()) {
            throw new BusinessException(AgentesErrorCode.URL_PROVEDOR_INVALIDA);
        }
        URI uri;
        try {
            uri = URI.create(url.trim());
        } catch (IllegalArgumentException e) {
            throw new BusinessException(AgentesErrorCode.URL_PROVEDOR_INVALIDA);
        }
        if (uri.getRawQuery() != null || uri.getRawFragment() != null) {
            throw new BusinessException(AgentesErrorCode.URL_PROVEDOR_INVALIDA);
        }
        return DestinoExterno.validar(uri, hostsPermitidos, resolvedor)
                .orElseThrow(() -> new BusinessException(AgentesErrorCode.URL_PROVEDOR_INVALIDA));
    }
}
