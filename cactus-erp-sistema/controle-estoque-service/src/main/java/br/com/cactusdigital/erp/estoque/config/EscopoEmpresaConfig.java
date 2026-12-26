package br.com.cactusdigital.erp.estoque.config;

import br.com.cactusdigital.erp.estoque.service.EscopoEmpresa;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Map;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Todo {@code empresaId} recebido na URL (parâmetro ou caminho) precisa ser o do usuário. */
@Configuration
public class EscopoEmpresaConfig implements WebMvcConfigurer {

    static class Interceptor implements HandlerInterceptor {
        @Override
        public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
            exigir(request.getParameter("empresaId"));
            if (request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE) instanceof Map<?, ?> variaveis) {
                exigir((String) variaveis.get("empresaId"));
            }
            return true;
        }

        private static void exigir(String empresaId) {
            if (empresaId != null && empresaId.matches("\\d{1,18}")) {
                EscopoEmpresa.exigir(Long.valueOf(empresaId));
            }
        }
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new Interceptor()).addPathPatterns("/api/v1/**");
    }
}
