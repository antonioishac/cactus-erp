package br.com.cactusdigital.erp.financeiro.specification;

import br.com.cactusdigital.erp.financeiro.entity.ModalidadeRecebivel;
import br.com.cactusdigital.erp.financeiro.entity.RecebivelCartao;
import br.com.cactusdigital.erp.financeiro.entity.SituacaoRecebivel;
import jakarta.persistence.criteria.Predicate;
import java.time.LocalDate;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.util.StringUtils;

/** Filtros dinâmicos de {@link RecebivelCartao} (JPA Criteria). Todos opcionais; os índices cobrem empresa + vencimento + situação. */
public final class RecebivelCartaoSpecifications {

    private RecebivelCartaoSpecifications() {
    }

    public static Specification<RecebivelCartao> comFiltros(Long empresaId, SituacaoRecebivel situacao, ModalidadeRecebivel modalidade,
            String bandeira, String adquirente, String nsu, String autorizacao, String pdvDispositivoId, Long vendaRegistroId,
            LocalDate vencimentoDe, LocalDate vencimentoAte, LocalDate vendaDe, LocalDate vendaAte, Boolean conciliado) {
        return (root, query, cb) -> {
            Predicate p = cb.conjunction();
            if (empresaId != null) {
                p = cb.and(p, cb.equal(root.get("empresaId"), empresaId));
            }
            if (situacao != null) {
                p = cb.and(p, cb.equal(root.get("situacao"), situacao));
            }
            if (modalidade != null) {
                p = cb.and(p, cb.equal(root.get("modalidade"), modalidade));
            }
            if (StringUtils.hasText(bandeira)) {
                p = cb.and(p, cb.equal(root.get("bandeira"), bandeira.trim().toUpperCase()));
            }
            if (StringUtils.hasText(adquirente)) {
                p = cb.and(p, cb.equal(cb.lower(root.get("adquirente")), adquirente.trim().toLowerCase()));
            }
            if (StringUtils.hasText(nsu)) {
                p = cb.and(p, cb.equal(root.get("nsu"), nsu.trim()));
            }
            if (StringUtils.hasText(autorizacao)) {
                p = cb.and(p, cb.equal(root.get("autorizacao"), autorizacao.trim()));
            }
            if (StringUtils.hasText(pdvDispositivoId)) {
                p = cb.and(p, cb.equal(root.get("pdvDispositivoId"), pdvDispositivoId.trim()));
            }
            if (vendaRegistroId != null) {
                p = cb.and(p, cb.equal(root.get("vendaRegistroId"), vendaRegistroId));
            }
            if (vencimentoDe != null) {
                p = cb.and(p, cb.greaterThanOrEqualTo(root.get("dataVencimento"), vencimentoDe));
            }
            if (vencimentoAte != null) {
                p = cb.and(p, cb.lessThanOrEqualTo(root.get("dataVencimento"), vencimentoAte));
            }
            if (vendaDe != null) {
                p = cb.and(p, cb.greaterThanOrEqualTo(root.get("dataVenda"), vendaDe));
            }
            if (vendaAte != null) {
                p = cb.and(p, cb.lessThanOrEqualTo(root.get("dataVenda"), vendaAte));
            }
            if (conciliado != null) {
                p = cb.and(p, cb.equal(root.get("conciliado"), conciliado));
            }
            return p;
        };
    }
}
