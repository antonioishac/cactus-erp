package br.com.cactusdigital.erp.cadastro.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.cadastro.dto.QualidadeProdutoRequest;
import br.com.cactusdigital.erp.cadastro.entity.Ncm;
import br.com.cactusdigital.erp.cadastro.entity.Produto;
import br.com.cactusdigital.erp.cadastro.entity.ProdutoUnidade;
import br.com.cactusdigital.erp.cadastro.mapper.ProdutoMapperImpl;
import br.com.cactusdigital.erp.cadastro.repository.NcmRepository;
import br.com.cactusdigital.erp.cadastro.repository.ProdutoRepository;
import br.com.cactusdigital.erp.cadastro.repository.ProdutoUnidadeRepository;
import jakarta.validation.Validation;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Correção de qualidade feita pelo agente: só muda o que veio, e carimba o produto para o PDV. */
class QualidadeProdutoTest {

    @Test
    void mudaSoOsCamposInformadosECarimba() {
        ProdutoRepository repositorio = mock(ProdutoRepository.class);
        NcmRepository ncms = mock(NcmRepository.class);
        ProdutoUnidadeRepository unidades = mock(ProdutoUnidadeRepository.class);
        ProdutoServiceImpl servico = new ProdutoServiceImpl(repositorio, unidades, null, null, null, ncms, null, null, null, new ProdutoMapperImpl(), org.mockito.Mockito.mock(br.com.cactusdigital.erp.cadastro.service.HistoricoPrecoService.class));
        Ncm ncm = Ncm.builder().codigo("22021000").build();
        ncm.setId(9L);
        ProdutoUnidade kg = ProdutoUnidade.builder().sigla("KG").build();
        kg.setId(3L);
        Produto produto = Produto.builder().nome("BANANA PRATA").gtin("123").build();
        produto.setId(5L);
        produto.setDataAtualizacao(Instant.parse("2026-01-01T00:00:00Z"));
        when(repositorio.findById(5L)).thenReturn(Optional.of(produto));
        when(ncms.findById(9L)).thenReturn(Optional.of(ncm));
        when(unidades.findById(3L)).thenReturn(Optional.of(kg));

        servico.corrigirQualidade(5L, new QualidadeProdutoRequest(9L, null, "Banana Prata", 3L, null, null));

        assertThat(produto.getNome()).isEqualTo("Banana Prata");
        assertThat(produto.getNcm()).isSameAs(ncm);
        assertThat(produto.getProdutoUnidade()).isSameAs(kg);
        assertThat(produto.getGtin()).isEqualTo("123");
        assertThat(produto.getDataAtualizacao()).isAfter(Instant.parse("2026-01-01T00:00:00Z"));
    }

    @Test
    void validacaoExigeAlgumCampoEGtinSoComDigitos() {
        try (var fabrica = Validation.buildDefaultValidatorFactory()) {
            var validador = fabrica.getValidator();
            assertThat(validador.validate(new QualidadeProdutoRequest(null, null, null, null, null, null))).hasSize(1);
            assertThat(validador.validate(new QualidadeProdutoRequest(null, "7891000100103", null, null, null, null))).isEmpty();
            assertThat(validador.validate(new QualidadeProdutoRequest(null, "789-1000", null, null, null, null))).isNotEmpty();
        }
    }
}
