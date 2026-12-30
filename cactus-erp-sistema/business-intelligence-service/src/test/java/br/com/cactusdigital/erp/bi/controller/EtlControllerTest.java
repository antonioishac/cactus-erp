package br.com.cactusdigital.erp.bi.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

import br.com.cactusdigital.erp.bi.service.EtlService;
import br.com.cactusdigital.erp.common.security.EscopoEmpresa;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

class EtlControllerTest {

    @AfterEach
    void limpar() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void etlManualRodaSemRestricaoDeEmpresaEDevolveOUsuario() {
        Jwt token = Jwt.withTokenValue("t").header("alg", "none")
                .claims(c -> c.putAll(Map.of("usuarioId", 1L, "empresaId", 1L))).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(token));
        EtlService service = mock(EtlService.class);
        Long[] durante = {-99L};
        doAnswer(i -> {
            durante[0] = EscopoEmpresa.restrita();
            return null;
        }).when(service).executar(any());

        new EtlController(service).executar(null);

        assertThat(durante[0]).isNull();
        assertThat(EscopoEmpresa.restrita()).isEqualTo(1L);
    }
}
