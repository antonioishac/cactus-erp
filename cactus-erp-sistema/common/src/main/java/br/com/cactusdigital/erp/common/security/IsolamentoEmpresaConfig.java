package br.com.cactusdigital.erp.common.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Sem {@code @Configuration} de propósito: só entra via {@link IsolamentoPorEmpresa}. */
public class IsolamentoEmpresaConfig {

    private static final String PARAMETRO = "empresaId";

    public static class Marcador {
    }

    @Bean
    Marcador isolamentoEmpresaMarcador() {
        return new Marcador();
    }

    @Bean
    WebMvcConfigurer isolamentoEmpresaWebMvc() {
        return new WebMvcConfigurer() {
            @Override
            public void addInterceptors(InterceptorRegistry registry) {
                registry.addInterceptor(new Interceptor()).addPathPatterns("/api/v1/**");
            }
        };
    }

    /** Roda depois do Spring Security: sem {@code empresaId} na URL, assume a empresa do usuário. */
    @Bean
    FilterRegistrationBean<OncePerRequestFilter> isolamentoEmpresaFiltro() {
        var registro = new FilterRegistrationBean<OncePerRequestFilter>(new EmpresaPadraoFilter());
        registro.addUrlPatterns("/api/v1/*");
        return registro;
    }

    public static class Interceptor implements HandlerInterceptor {
        @Override
        public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
            String[] parametros = request.getParameterValues(PARAMETRO);
            if (parametros != null) {
                for (String valor : parametros) {
                    exigir(valor);
                }
            }
            if (request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE) instanceof Map<?, ?> variaveis) {
                exigir((String) variaveis.get(PARAMETRO));
            }
            return true;
        }

        private static void exigir(String empresaId) {
            if (empresaId != null && empresaId.strip().matches("\\d{1,18}")) {
                EscopoEmpresa.exigir(Long.valueOf(empresaId.strip()));
            }
        }
    }

    public static class EmpresaPadraoFilter extends OncePerRequestFilter {
        @Override
        protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                throws ServletException, IOException {
            Long empresaId = EscopoEmpresa.restrita();
            String informado = request.getParameter(PARAMETRO);
            if (empresaId == null || (informado != null && !informado.isBlank())) {
                chain.doFilter(request, response);
                return;
            }
            Map<String, String[]> parametros = new LinkedHashMap<>(request.getParameterMap());
            parametros.put(PARAMETRO, new String[] {empresaId.toString()});
            chain.doFilter(new HttpServletRequestWrapper(request) {
                @Override
                public String getParameter(String nome) {
                    String[] valores = parametros.get(nome);
                    return valores == null ? null : valores[0];
                }

                @Override
                public String[] getParameterValues(String nome) {
                    return parametros.get(nome);
                }

                @Override
                public Map<String, String[]> getParameterMap() {
                    return Collections.unmodifiableMap(parametros);
                }

                @Override
                public Enumeration<String> getParameterNames() {
                    return Collections.enumeration(parametros.keySet());
                }
            }, response);
        }
    }
}
