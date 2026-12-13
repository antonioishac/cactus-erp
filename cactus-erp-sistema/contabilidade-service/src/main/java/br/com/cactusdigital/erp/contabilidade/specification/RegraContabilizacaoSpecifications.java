package br.com.cactusdigital.erp.contabilidade.specification;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.contabilidade.entity.EventoContabil;
import br.com.cactusdigital.erp.contabilidade.entity.RegraContabilizacao;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

/** Filtros dinâmicos de listagem de regras; filtro nulo é ignorado (mesmo padrão dos demais serviços). */
public final class RegraContabilizacaoSpecifications {

    private RegraContabilizacaoSpecifications() {
    }

    public static Specification<RegraContabilizacao> filtrar(Long empresaId, EventoContabil evento, Situacao situacao) {
        return (root, query, cb) -> {
            Predicate predicate = cb.equal(root.get("empresaId"), empresaId);
            if (evento != null) {
                predicate = cb.and(predicate, cb.equal(root.get("evento"), evento));
            }
            if (situacao != null) {
                predicate = cb.and(predicate, cb.equal(root.get("situacao"), situacao));
            }
            return predicate;
        };
    }
}
