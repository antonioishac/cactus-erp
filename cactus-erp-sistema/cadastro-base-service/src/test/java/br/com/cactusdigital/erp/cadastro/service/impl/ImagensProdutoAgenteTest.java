package br.com.cactusdigital.erp.cadastro.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.cadastro.dto.ProdutoImagemDTO;
import br.com.cactusdigital.erp.cadastro.entity.Produto;
import br.com.cactusdigital.erp.cadastro.entity.ProdutoImagem;
import br.com.cactusdigital.erp.cadastro.mapper.ProdutoMapperImpl;
import br.com.cactusdigital.erp.cadastro.repository.ProdutoRepository;
import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Anexar/remover foto (o que o agente de imagens usa): a primeira vira principal e o produto é carimbado para o PDV. */
class ImagensProdutoAgenteTest {

    private ProdutoRepository repositorio;
    private ProdutoServiceImpl servico;
    private Produto produto;

    @BeforeEach
    void preparar() {
        repositorio = mock(ProdutoRepository.class);
        servico = new ProdutoServiceImpl(repositorio, null, null, null, null, null, null, null, null, new ProdutoMapperImpl(), org.mockito.Mockito.mock(br.com.cactusdigital.erp.cadastro.service.HistoricoPrecoService.class));
        produto = Produto.builder().nome("Refrigerante").build();
        produto.setId(11L);
        produto.setDataAtualizacao(Instant.parse("2026-01-01T00:00:00Z"));
        when(repositorio.findById(11L)).thenReturn(Optional.of(produto));
    }

    private static ProdutoImagemDTO dto(String url, boolean principal) {
        return new ProdutoImagemDTO(url, "hash-" + url, principal, 0, Situacao.ATIVO);
    }

    @Test
    void primeiraFotoViraPrincipalECarimbaOProduto() {
        servico.adicionarImagem(11L, dto("http://x/1.jpg", false));

        assertThat(produto.getImagens()).hasSize(1);
        assertThat(produto.getImagens().get(0).isPrincipal()).isTrue();
        assertThat(produto.getDataAtualizacao()).isAfter(Instant.parse("2026-01-01T00:00:00Z"));
    }

    @Test
    void segundaFotoNaoRoubaAPrincipalSalvoSePedido() {
        servico.adicionarImagem(11L, dto("http://x/1.jpg", false));
        servico.adicionarImagem(11L, dto("http://x/2.jpg", false));
        assertThat(produto.getImagens()).extracting(ProdutoImagem::isPrincipal).containsExactly(true, false);

        servico.adicionarImagem(11L, dto("http://x/3.jpg", true));
        assertThat(produto.getImagens()).extracting(ProdutoImagem::isPrincipal).containsExactly(false, false, true);
    }

    @Test
    void removerPelaUrlDevolveAPrincipalAOutraFotoECarimba() {
        servico.adicionarImagem(11L, dto("http://x/1.jpg", false));
        servico.adicionarImagem(11L, dto("http://x/2.jpg", false));
        produto.setDataAtualizacao(Instant.parse("2026-01-01T00:00:00Z"));

        servico.removerImagem(11L, "http://x/1.jpg");

        assertThat(produto.getImagens()).extracting(ProdutoImagem::getUrl).containsExactly("http://x/2.jpg");
        assertThat(produto.getImagens().get(0).isPrincipal()).isTrue();
        assertThat(produto.getDataAtualizacao()).isAfter(Instant.parse("2026-01-01T00:00:00Z"));
    }

    @Test
    void removerFotoQueNaoExisteERecusado() {
        assertThatThrownBy(() -> servico.removerImagem(11L, "http://x/nao-existe.jpg")).isInstanceOf(NotFoundException.class);
    }
}
