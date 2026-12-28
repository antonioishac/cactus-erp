package br.com.cactusdigital.erp.cadastro.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.cadastro.dto.ProdutoIdentificacao;
import br.com.cactusdigital.erp.cadastro.dto.ProdutoResponse;
import br.com.cactusdigital.erp.cadastro.service.ProdutoService;
import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;

class ProdutoIdentificacaoAcessoTest {

    @Configuration
    @EnableMethodSecurity
    static class Seguranca {
    }

    @AfterEach
    void limpar() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void quemSoContaIdentificaMasNaoAbreOCadastro() {
        ProdutoService service = mock(ProdutoService.class);
        ProdutoResponse produto = mock(ProdutoResponse.class);
        when(produto.nome()).thenReturn("Arroz");
        when(produto.codigosBarras()).thenReturn(List.of());
        when(service.buscarPorId(1L)).thenReturn(produto);

        try (var contexto = new AnnotationConfigApplicationContext()) {
            contexto.register(Seguranca.class);
            contexto.registerBean(ProdutoIdentificacaoController.class,
                    () -> new ProdutoIdentificacaoController(service));
            contexto.registerBean(ProdutoController.class, () -> new ProdutoController(service));
            contexto.refresh();
            var identificacao = contexto.getBean(ProdutoIdentificacaoController.class);
            var cadastro = contexto.getBean(ProdutoController.class);

            logado("ESTOQUE_INVENTARIO_CONTAR");
            assertThat(identificacao.buscarPorId(1L).nome()).isEqualTo("Arroz");
            assertThatThrownBy(() -> cadastro.buscarPorId(1L)).isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> cadastro.listar(null, null, null, null, null, null, null, Pageable.unpaged()))
                    .isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> cadastro.listarSemImagem(Pageable.unpaged()))
                    .isInstanceOf(AccessDeniedException.class);

            logado("ESTOQUE_CONSULTAR");
            assertThatThrownBy(() -> identificacao.buscarPorId(1L)).isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> identificacao.buscarPorCodigo("1")).isInstanceOf(AccessDeniedException.class);
        }
    }

    @Test
    void respostaNaoTemPrecoNemCusto() {
        assertThat(Arrays.stream(ProdutoIdentificacao.class.getRecordComponents()).map(RecordComponent::getName))
                .containsExactly("id", "nome", "codigoInterno", "gtin", "unidade", "codigosBarras");
    }

    private static void logado(String authority) {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("u", "n", authority));
    }
}
