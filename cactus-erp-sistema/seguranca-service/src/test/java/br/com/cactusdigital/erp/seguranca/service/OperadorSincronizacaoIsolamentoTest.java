package br.com.cactusdigital.erp.seguranca.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import br.com.cactusdigital.erp.seguranca.repository.UsuarioPapelEmpresaRepository;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

class OperadorSincronizacaoIsolamentoTest {

    @AfterEach
    void limpar() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void usuarioNaoListaOperadoresDeOutraEmpresa() {
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(Jwt.withTokenValue("t")
                .header("alg", "none").claims(c -> c.putAll(Map.of("usuarioId", 1L, "empresaId", 1L))).build(), List.of()));
        var service = new OperadorSincronizacaoService(mock(UsuarioPapelEmpresaRepository.class));

        assertThatThrownBy(() -> service.listarPorEmpresa(2L)).isInstanceOf(AccessDeniedException.class);
    }
}
