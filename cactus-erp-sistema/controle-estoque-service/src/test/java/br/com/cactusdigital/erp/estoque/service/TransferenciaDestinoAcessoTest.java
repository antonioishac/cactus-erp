package br.com.cactusdigital.erp.estoque.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.estoque.dto.TransferenciaEstoqueRequest;
import br.com.cactusdigital.erp.estoque.dto.TransferenciaRecebimentoRequest;
import br.com.cactusdigital.erp.estoque.entity.SituacaoTransferencia;
import br.com.cactusdigital.erp.estoque.entity.TransferenciaEstoque;
import java.util.Optional;
import br.com.cactusdigital.erp.estoque.entity.Deposito;
import br.com.cactusdigital.erp.estoque.mapper.EstoqueMapper;
import br.com.cactusdigital.erp.estoque.repository.TransferenciaEstoqueRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

class TransferenciaDestinoAcessoTest {

    private final TransferenciaEstoqueRepository repository = mock(TransferenciaEstoqueRepository.class);
    private final DepositoService depositos = mock(DepositoService.class);
    private final EmpresasDoUsuario empresas = mock(EmpresasDoUsuario.class);
    private final ControleProdutoService produtos = mock(ControleProdutoService.class);
    private final TransferenciaEstoqueService service = new TransferenciaEstoqueService(repository, depositos,
            mock(EstoqueMovimentoService.class), mock(SaldoEstoqueService.class), mock(EstoqueMapper.class), empresas,
            mock(ReservaEstoqueService.class), produtos,
            mock(org.springframework.transaction.PlatformTransactionManager.class),
            mock(br.com.cactusdigital.erp.estoque.repository.LoteRepository.class),
            mock(br.com.cactusdigital.erp.estoque.repository.SaldoEstoqueLoteRepository.class),
            mock(br.com.cactusdigital.erp.estoque.repository.SaldoEstoqueRepository.class));

    @AfterEach
    void limpar() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void destinoForaDasFiliaisDoUsuarioENegado() {
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "none").claim("usuarioId", 1L).claim("empresaId", 1L).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
        when(depositos.buscarEntidade(10L)).thenReturn(Deposito.builder().empresaId(1L).build());
        when(depositos.buscarEntidade(20L)).thenReturn(Deposito.builder().empresaId(3L).build());
        when(empresas.listar()).thenReturn(List.of(new EmpresasDoUsuario.Acesso(2L, Set.of("ESTOQUE_CONSULTAR"))));

        var request = new TransferenciaEstoqueRequest(5L, 10L, 20L, null, BigDecimal.ONE, null);

        assertThatThrownBy(() -> service.criar(request)).isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(repository);
    }

    @Test
    void cadastroForaDoArNaoGravaTransferencia() {
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "none").claim("usuarioId", 1L).claim("empresaId", 1L).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
        when(depositos.buscarEntidade(10L)).thenReturn(Deposito.builder().empresaId(1L).build());
        when(depositos.buscarEntidade(20L)).thenReturn(Deposito.builder().empresaId(1L).build());
        org.mockito.Mockito.doThrow(new org.springframework.web.client.ResourceAccessException("fora do ar"))
                .when(produtos).exigirAtivos(org.mockito.ArgumentMatchers.any());

        var request = new TransferenciaEstoqueRequest(5L, 10L, 20L, null, BigDecimal.ONE, null);

        assertThatThrownBy(() -> service.criar(request))
                .isInstanceOf(org.springframework.web.client.ResourceAccessException.class);
        verifyNoInteractions(repository);
    }

    @Test
    void recebimentoComFaltaExigeMotivo() {
        var t = TransferenciaEstoque.builder().quantidade(BigDecimal.TEN).situacao(SituacaoTransferencia.EM_TRANSITO)
                .depositoDestino(Deposito.builder().empresaId(1L).build()).build();
        when(repository.buscarParaAtualizar(7L)).thenReturn(Optional.of(t));

        var conferencia = new TransferenciaRecebimentoRequest(BigDecimal.ONE, " ");

        assertThatThrownBy(() -> service.receber(7L, conferencia, 1L)).isInstanceOf(BusinessException.class);
    }
}
