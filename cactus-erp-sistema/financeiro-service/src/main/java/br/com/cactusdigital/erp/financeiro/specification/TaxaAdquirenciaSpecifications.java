package br.com.cactusdigital.erp.financeiro.specification;

import br.com.cactusdigital.erp.financeiro.entity.ModalidadeRecebivel;
import br.com.cactusdigital.erp.financeiro.entity.TaxaAdquirencia;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.util.StringUtils;

/** Filtros dinâmicos de {@link TaxaAdquirencia} (JPA Criteria). */
public final class TaxaAdquirenciaSpecifications {

    private TaxaAdquirenciaSpecifications() {
    }

    public static Specification<TaxaAdquirencia> comFiltros(Long empresaId, String bandeira, ModalidadeRecebivel modalidade, Boolean ativo) {
        return (root, query, cb) -> {
            Predicate p = cb.conjunction();
            if (empresaId != null) {
                p = cb.and(p, cb.equal(root.get("empresaId"), empresaId));
            }
            if (StringUtils.hasText(bandeira)) {
                p = cb.and(p, cb.equal(root.get("bandeira"), TaxaAdquirencia.normalizarBandeira(bandeira)));
            }
            if (modalidade != null) {
                p = cb.and(p, cb.equal(root.get("modalidade"), modalidade));
            }
            if (ativo != null) {
                p = cb.and(p, cb.equal(root.get("ativo"), ativo));
            }
            return p;
        };
    }
}
