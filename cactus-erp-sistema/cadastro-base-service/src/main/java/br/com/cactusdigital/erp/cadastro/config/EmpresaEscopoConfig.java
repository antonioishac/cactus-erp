package br.com.cactusdigital.erp.cadastro.config;

import br.com.cactusdigital.erp.common.security.EscopoEmpresa;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Map;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Em {@code /empresas/{id}} o id é a própria empresa: alterar o cadastro ou acessar os registros filhos (configuração,
 * regime, numeração, logo) só na empresa do token. Listar e consultar a empresa continua livre (seleção de empresa).
 */
@Configuration
public class EmpresaEscopoConfig implements WebMvcConfigurer {

    private static final String PADRAO = "/api/v1/empresas/{id}";

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
                Object rota = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
                if (PADRAO.equals(String.valueOf(rota)) && "GET".equals(request.getMethod())) {
                    return true;
                }
                if (request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE) instanceof Map<?, ?> variaveis
                        && variaveis.get("id") instanceof String id && id.matches("\\d{1,18}")) {
                    EscopoEmpresa.exigir(Long.valueOf(id));
                }
                return true;
            }
        }).addPathPatterns("/api/v1/empresas/**");
    }
}
