package br.com.cactusdigital.erp.loja.repository;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.loja.dto.SugestoesBuscaResponse;
import jakarta.persistence.EntityManager;
import java.util.List;
import org.springframework.stereotype.Repository;

/** Categorias e marcas para o autocomplete (texto sem acento/maiúscula, pela collation das colunas). */
@Repository
public class VitrineSugestoes {

    private final EntityManager em;

    public VitrineSugestoes(EntityManager em) {
        this.em = em;
    }

    public List<SugestoesBuscaResponse.Categoria> categorias(Long lojaId, String termo, int limite) {
        List<?> linhas = em.createQuery("SELECT c.id, c.nome FROM CategoriaLoja c WHERE c.lojaId = :l AND c.situacao = :a "
                        + "AND c.nome LIKE :q ORDER BY c.nome")
                .setParameter("l", lojaId).setParameter("a", Situacao.ATIVO)
                .setParameter("q", "%" + VitrineBusca.escapar(termo) + "%").setMaxResults(limite).getResultList();
        return linhas.stream().map(o -> (Object[]) o)
                .map(l -> new SugestoesBuscaResponse.Categoria((Long) l[0], (String) l[1])).toList();
    }

    @SuppressWarnings("unchecked")
    public List<String> marcas(Long lojaId, String termo, int limite) {
        return em.createQuery("SELECT DISTINCT p.marca FROM ProdutoLoja p WHERE p.lojaId = :l AND p.situacao = :a "
                        + "AND p.marca LIKE :q ORDER BY p.marca")
                .setParameter("l", lojaId).setParameter("a", Situacao.ATIVO)
                .setParameter("q", "%" + VitrineBusca.escapar(termo) + "%").setMaxResults(limite).getResultList();
    }
}
