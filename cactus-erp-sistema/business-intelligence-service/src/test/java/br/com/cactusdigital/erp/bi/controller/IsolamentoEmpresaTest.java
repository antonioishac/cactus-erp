package br.com.cactusdigital.erp.bi.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import br.com.cactusdigital.erp.bi.CactusBiApplication;
import br.com.cactusdigital.erp.bi.service.IndicadoresProducaoService;
import br.com.cactusdigital.erp.common.security.IsolamentoEmpresaConfig;
import br.com.cactusdigital.erp.common.security.IsolamentoPorEmpresa;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class IsolamentoEmpresaTest {

    @AfterEach
    void limpar() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void usuarioNaoConsultaIndicadoresDeOutraEmpresa() {
        assertThat(CactusBiApplication.class.isAnnotationPresent(IsolamentoPorEmpresa.class)).isTrue();
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "none").claim("usuarioId", 1L).claim("empresaId", 1L).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
        var mvc = MockMvcBuilders
                .standaloneSetup(new IndicadoresProducaoController(mock(IndicadoresProducaoService.class)))
                .addInterceptors(new IsolamentoEmpresaConfig.Interceptor())
                .build();

        assertThatThrownBy(() -> mvc.perform(get("/api/v1/indicadores/producao").param("empresaId", "2")))
                .hasRootCauseInstanceOf(AccessDeniedException.class);
    }
}
