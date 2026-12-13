package br.com.cactusdigital.erp.contabilidade.specification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.contabilidade.entity.EventoContabil;
import br.com.cactusdigital.erp.contabilidade.entity.RegraContabilizacao;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.junit.jupiter.api.Test;

/** Regressão: o filtro por empresa sozinho (evento e situação nulos) devolvia 500 por {@code Specification.and(null)}. */
class RegraContabilizacaoSpecificationsTest {

    @SuppressWarnings("unchecked")
    @Test
    void filtroSoPorEmpresaMontaPredicadoSemLancarExcecao() {
        Root<RegraContabilizacao> root = mock(Root.class);
        CriteriaQuery<?> query = mock(CriteriaQuery.class);
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        Path<Object> caminho = mock(Path.class);
        Predicate empresa = mock(Predicate.class);
        when(root.get("empresaId")).thenReturn(caminho);
        when(cb.equal(caminho, 1L)).thenReturn(empresa);

        Predicate resultado = RegraContabilizacaoSpecifications.filtrar(1L, null, null).toPredicate(root, query, cb);

        assertThat(resultado).isSameAs(empresa);
        verify(cb, org.mockito.Mockito.never()).and(any(Predicate.class), any(Predicate.class));
    }

    @SuppressWarnings("unchecked")
    @Test
    void eventoESituacaoEntramQuandoInformados() {
        Root<RegraContabilizacao> root = mock(Root.class);
        CriteriaQuery<?> query = mock(CriteriaQuery.class);
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        Path<Object> caminho = mock(Path.class);
        Predicate p = mock(Predicate.class);
        when(root.get(any(String.class))).thenReturn(caminho);
        when(cb.equal(any(Path.class), any(Object.class))).thenReturn(p);
        when(cb.and(any(Predicate.class), any(Predicate.class))).thenReturn(p);

        RegraContabilizacaoSpecifications.filtrar(1L, EventoContabil.VENDA_FATURADA, Situacao.ATIVO).toPredicate(root, query, cb);

        verify(cb, org.mockito.Mockito.times(2)).and(any(Predicate.class), any(Predicate.class));
    }
}
