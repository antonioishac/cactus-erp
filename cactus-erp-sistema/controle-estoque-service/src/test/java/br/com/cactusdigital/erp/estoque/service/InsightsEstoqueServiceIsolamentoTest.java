package br.com.cactusdigital.erp.estoque.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import br.com.cactusdigital.erp.estoque.repository.InsightsEstoqueRepository;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

class InsightsEstoqueServiceIsolamentoTest {

    @AfterEach
    void limpar() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void usuarioNaoConsultaOutraEmpresa() {
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(Jwt.withTokenValue("t")
                .header("alg", "none").claims(c -> c.putAll(Map.of("usuarioId", 1L, "empresaId", 1L))).build(), List.of()));
        var service = new InsightsEstoqueService(mock(InsightsEstoqueRepository.class));
        assertThatThrownBy(() -> service.perdasSuspeitas(2L, 30, 1)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.reposicao(2L, 30, 7, 30)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.ruptura(2L, 30)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.ruptura(2L, 30, List.of())).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.negativos(2L)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.parados(2L, 30)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.vencimentos(2L, 30, null)).isInstanceOf(AccessDeniedException.class);
    }
}
