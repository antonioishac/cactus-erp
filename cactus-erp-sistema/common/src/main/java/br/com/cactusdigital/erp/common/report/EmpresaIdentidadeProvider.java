package br.com.cactusdigital.erp.common.report;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.imageio.ImageIO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Identidade visual dos relatórios: nome, CNPJ, endereço e logo da empresa da sessão, lidos do cadastro-base
 * (repassando o token do próprio usuário — a rota só devolve a empresa dele). Sem logo cadastrado, sem token ou com o
 * cadastro fora do ar, o relatório sai com a marca Cactus: nunca falha por causa do cabeçalho.
 */
@Component
public class EmpresaIdentidadeProvider {

    private static final Logger log = LoggerFactory.getLogger(EmpresaIdentidadeProvider.class);
    private static final Duration VALIDADE = Duration.ofMinutes(5);
    private static final String LOGO_PADRAO = "reports/branding/cactus-horizontal-positivo.png";

    private record Entrada(Dados dados, Instant expira) {
    }

    private record Dados(EmpresaIdentidade identidade, BufferedImage logo) {
    }

    private final Map<Long, Entrada> cache = new ConcurrentHashMap<>();
    private final RestClient restClient;
    private volatile BufferedImage logoPadrao;

    public EmpresaIdentidadeProvider(
            @Value("${cactus.clients.cadastro-base-service.base-url:${CACTUS_CADASTRO_BASE_URL:http://localhost:8081}}") String baseUrl) {
        this.restClient = RestClient.builder().baseUrl(baseUrl).build();
    }

    /** Parâmetros {@code P_EMPRESA_*}, {@code P_LOGO} e {@code P_EMITIDO_POR} para o template. */
    public Map<String, Object> parametros() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        Dados dados = auth instanceof JwtAuthenticationToken jwtAuth ? carregar(jwtAuth.getToken()) : null;
        Map<String, Object> p = new HashMap<>();
        EmpresaIdentidade e = dados == null ? null : dados.identidade();
        p.put("P_EMPRESA_NOME", e == null ? "Cactus ERP" : nome(e));
        p.put("P_EMPRESA_DOC", e == null ? "" : documento(e));
        p.put("P_EMPRESA_ENDERECO", e == null || e.endereco() == null ? "" : e.endereco());
        p.put("P_EMPRESA_CONTATO", e == null ? "" : contato(e));
        p.put("P_LOGO", dados != null && dados.logo() != null ? dados.logo() : logoPadrao());
        Object login = auth instanceof JwtAuthenticationToken j ? j.getToken().getClaims().get("login") : null;
        String quem = login != null ? login.toString() : "sistema";
        p.put("P_EMITIDO_POR", quem);
        return p;
    }

    private Dados carregar(Jwt jwt) {
        Number empresa = jwt.getClaim("empresaId");
        if (empresa == null) {
            return null;
        }
        Entrada atual = cache.get(empresa.longValue());
        if (atual != null && atual.expira().isAfter(Instant.now())) {
            return atual.dados();
        }
        Dados novo = null;
        try {
            EmpresaIdentidade id = restClient.get().uri("/api/v1/empresas/identidade")
                    .headers(h -> h.setBearerAuth(jwt.getTokenValue())).retrieve().body(EmpresaIdentidade.class);
            novo = new Dados(id, id == null ? null : decodificar(id.logoBase64()));
        } catch (RuntimeException ex) {
            log.warn("Identidade da empresa indisponível para o relatório (usando marca Cactus): {}", ex.getMessage());
        }
        if (novo != null) {
            cache.put(empresa.longValue(), new Entrada(novo, Instant.now().plus(VALIDADE)));
        }
        return novo;
    }

    private static BufferedImage decodificar(String base64) {
        if (base64 == null || base64.isBlank()) {
            return null;
        }
        try {
            return ImageIO.read(new ByteArrayInputStream(Base64.getDecoder().decode(base64)));
        } catch (Exception ex) {
            log.warn("Logo da empresa inválido, usando marca Cactus: {}", ex.getMessage());
            return null;
        }
    }

    private BufferedImage logoPadrao() {
        BufferedImage img = logoPadrao;
        if (img == null) {
            try (InputStream in = EmpresaIdentidadeProvider.class.getClassLoader().getResourceAsStream(LOGO_PADRAO)) {
                img = in == null ? null : ImageIO.read(in);
            } catch (Exception ex) {
                log.warn("Logo padrão Cactus indisponível: {}", ex.getMessage());
            }
            logoPadrao = img;
        }
        return img;
    }

    private static String nome(EmpresaIdentidade e) {
        return e.razaoSocial() != null && !e.razaoSocial().isBlank() ? e.razaoSocial() : String.valueOf(e.nomeFantasia());
    }

    private static String documento(EmpresaIdentidade e) {
        StringBuilder sb = new StringBuilder();
        if (e.cnpj() != null && !e.cnpj().isBlank()) {
            sb.append("CNPJ ").append(formatarCnpj(e.cnpj()));
        }
        if (e.inscricaoEstadual() != null && !e.inscricaoEstadual().isBlank()) {
            sb.append(sb.isEmpty() ? "" : "  |  ").append("IE ").append(e.inscricaoEstadual());
        }
        return sb.toString();
    }

    static String formatarCnpj(String cnpj) {
        String d = cnpj.replaceAll("[^0-9A-Za-z]", "");
        return d.length() == 14
                ? d.substring(0, 2) + "." + d.substring(2, 5) + "." + d.substring(5, 8) + "/" + d.substring(8, 12) + "-" + d.substring(12)
                : cnpj;
    }

    private static String contato(EmpresaIdentidade e) {
        StringBuilder sb = new StringBuilder();
        for (String s : new String[] {e.telefone(), e.email(), e.site()}) {
            if (s != null && !s.isBlank()) {
                sb.append(sb.isEmpty() ? "" : "  |  ").append(s);
            }
        }
        return sb.toString();
    }
}
