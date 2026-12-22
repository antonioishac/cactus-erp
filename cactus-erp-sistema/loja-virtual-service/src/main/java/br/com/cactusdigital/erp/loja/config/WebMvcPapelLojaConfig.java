package br.com.cactusdigital.erp.loja.config;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
@RequiredArgsConstructor
public class WebMvcPapelLojaConfig implements WebMvcConfigurer {

    private final PapelLojaInterceptor papelLojaInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(papelLojaInterceptor).addPathPatterns("/api/v1/**");
    }
}
