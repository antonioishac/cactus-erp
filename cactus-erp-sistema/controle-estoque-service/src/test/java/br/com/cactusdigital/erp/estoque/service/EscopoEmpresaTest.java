package br.com.cactusdigital.erp.estoque.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.estoque.entity.Deposito;
import br.com.cactusdigital.erp.estoque.mapper.EstoqueMapper;
import br.com.cactusdigital.erp.estoque.repository.DepositoRepository;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

class EscopoEmpresaTest {

    private final DepositoRepository repository = mock(DepositoRepository.class);
    private final DepositoService service = new DepositoService(repository, mock(EstoqueMapper.class));

    @AfterEach
    void limpar() {
        SecurityContextHolder.clearContext();
    }

    private static void autenticar(Map<String, Object> claims) {
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "none").claims(c -> c.putAll(claims)).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }

    @Test
    void usuarioNaoAcessaDepositoDeOutraEmpresa() {
        when(repository.findById(5L)).thenReturn(Optional.of(Deposito.builder().empresaId(2L).build()));
        autenticar(Map.of("usuarioId", 1L, "empresaId", 1L));

        assertThatThrownBy(() -> service.buscarPorId(5L)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.listarAtivosDaEmpresa(2L)).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void tokenDeServicoNaoTemRestricao() {
        when(repository.findById(5L)).thenReturn(Optional.of(Deposito.builder().empresaId(2L).build()));
        autenticar(Map.of("sub", "sincronizacao-service"));

        service.buscarPorId(5L);
    }
}
