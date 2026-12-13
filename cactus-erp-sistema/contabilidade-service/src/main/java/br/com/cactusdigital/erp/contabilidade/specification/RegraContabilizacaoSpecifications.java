package br.com.cactusdigital.erp.contabilidade.specification;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.contabilidade.entity.EventoContabil;
import br.com.cactusdigital.erp.contabilidade.entity.RegraContabilizacao;
import org.springframework.data.jpa.domain.Specification;

/** Filtros dinâmicos de listagem de regras; filtro nulo é ignorado. */
public final class RegraContabilizacaoSpecifications {

    private RegraContabilizacaoSpecifications() {
    }

    public static Specification<RegraContabilizacao> daEmpresa(Long empresaId) {
        return (root, query, cb) -> cb.equal(root.get("empresaId"), empresaId);
    }

    public static Specification<RegraContabilizacao> doEvento(EventoContabil evento) {
        return evento == null ? null : (root, query, cb) -> cb.equal(root.get("evento"), evento);
    }

    public static Specification<RegraContabilizacao> comSituacao(Situacao situacao) {
        return situacao == null ? null : (root, query, cb) -> cb.equal(root.get("situacao"), situacao);
    }

    public static Specification<RegraContabilizacao> filtrar(Long empresaId, EventoContabil evento, Situacao situacao) {
        return Specification.where(daEmpresa(empresaId)).and(doEvento(evento)).and(comSituacao(situacao));
    }
}
