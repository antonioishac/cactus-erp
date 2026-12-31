package br.com.cactusdigital.erp.compras.service;

import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.compras.entity.RequisicaoCompra;
import br.com.cactusdigital.erp.compras.mapper.ComprasMapper;
import br.com.cactusdigital.erp.compras.repository.RequisicaoCompraRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RequisicaoCompraEmpresaTest {

    private final RequisicaoCompraRepository repository = mock(RequisicaoCompraRepository.class);
    private final RequisicaoCompraService service = new RequisicaoCompraService(repository, mock(ComprasMapper.class),
            mock(br.com.cactusdigital.erp.compras.client.CadastroClient.class));

    @AfterEach
    void limpar() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void naoAlcancaOutraEmpresa() {
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "none").claim("empresaId", 1L).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
        when(repository.findById(9L)).thenReturn(Optional.of(RequisicaoCompra.builder().empresaId(2L).build()));

        assertThatThrownBy(() -> service.listar(2L, null, Pageable.unpaged())).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.buscarPorId(9L)).isInstanceOf(NotFoundException.class);
    }
}
