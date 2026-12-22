package br.com.cactusdigital.erp.loja.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.loja.repository.UsuarioLojaRepository;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

class PapelLojaInterceptorTest {

    UsuarioLojaRepository repository = mock(UsuarioLojaRepository.class);
    PapelLojaInterceptor interceptor = new PapelLojaInterceptor(repository);

    @BeforeEach
    void autenticar() {
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "none").claim("lojaId", 5L).claim("login", "fora@x.com")
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60)).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
        when(repository.findByLojaIdAndEmail(anyLong(), anyString())).thenReturn(Optional.empty());
    }

    @AfterEach
    void limpar() {
        SecurityContextHolder.clearContext();
    }

    private boolean chamar(String caminho) {
        return interceptor.preHandle(new MockHttpServletRequest("PUT", caminho), new MockHttpServletResponse(), new Object());
    }

    @Test
    void foraDaEquipeEhNegadoQuandoALojaTemMembros() {
        when(repository.existsByLojaId(5L)).thenReturn(true);
        assertThatThrownBy(() -> chamar("/api/v1/lojas/5/tema")).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> chamar("/api/v1/lojas/5/%74ema")).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void lojaSemEquipeMantemOComportamentoAnterior() {
        when(repository.existsByLojaId(5L)).thenReturn(false);
        assertThat(chamar("/api/v1/lojas/5/tema")).isTrue();
    }
}
