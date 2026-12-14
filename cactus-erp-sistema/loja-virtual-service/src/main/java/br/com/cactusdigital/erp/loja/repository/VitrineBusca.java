package br.com.cactusdigital.erp.loja.repository;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.loja.dto.FacetasVitrineResponse;
import br.com.cactusdigital.erp.loja.dto.FiltroVitrine;
import br.com.cactusdigital.erp.loja.entity.ProdutoLoja;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** Busca e facetas da vitrine. Só o que varia é concatenado; os valores vão sempre como parâmetro. */
@Repository
public class VitrineBusca {

    private static final String PRECO = "COALESCE(v.precoPromocional, v.precoVenda)";
    private static final String PRECO_MINIMO_DO_PRODUTO = "(SELECT MIN(COALESCE(o.precoPromocional, o.precoVenda)) "
            + "FROM VarianteProdutoLoja o WHERE o.produtoLoja = p AND o.situacao = :ativo)";

    private final EntityManager em;

    public VitrineBusca(EntityManager em) {
        this.em = em;
    }

    public Page<ProdutoLoja> buscar(Long lojaId, FiltroVitrine filtro, Pageable pageable) {
        Map<String, Object> parametros = new HashMap<>();
        StringBuilder where = new StringBuilder(base(lojaId, filtro, parametros));
        StringBuilder variante = new StringBuilder();
        if (filtro.precoMinimo() != null) {
            variante.append(" AND ").append(PRECO).append(" >= :min");
            parametros.put("min", filtro.precoMinimo());
        }
        if (filtro.precoMaximo() != null) {
            variante.append(" AND ").append(PRECO).append(" <= :max");
            parametros.put("max", filtro.precoMaximo());
        }
        if (filtro.somenteDisponiveis()) {
            variante.append(" AND v.estoqueQuantidade > v.estoqueReservado");
        }
        int i = 0;
        for (var atributo : filtro.atributos().entrySet()) {
            variante.append(" AND EXISTS (SELECT 1 FROM VarianteAtributoValor a").append(i)
                    .append(" WHERE a").append(i).append(".varianteProdutoLoja = v AND a").append(i)
                    .append(".atributoCategoria.nome = :n").append(i).append(" AND a").append(i)
                    .append(".valor IN :vs").append(i).append(")");
            parametros.put("n" + i, atributo.getKey());
            parametros.put("vs" + i, atributo.getValue());
            i++;
        }
        boolean filtraVariante = !variante.isEmpty();
        if (filtraVariante) {
            where.append(" AND EXISTS (SELECT 1 FROM VarianteProdutoLoja v WHERE v.produtoLoja = p AND v.situacao = :ativo")
                    .append(variante).append(")");
            parametros.put("ativo", Situacao.ATIVO);
        }

        Query contagem = em.createQuery("SELECT COUNT(p) " + where);
        parametros.forEach(contagem::setParameter);
        long total = (Long) contagem.getSingleResult();

        String ordem = switch (filtro.ordem()) {
            case NOME -> "p.nome ASC";
            case MENOR_PRECO -> PRECO_MINIMO_DO_PRODUTO + " ASC";
            case MAIOR_PRECO -> PRECO_MINIMO_DO_PRODUTO + " DESC";
        };
        var consulta = em.createQuery("SELECT p " + where + " ORDER BY " + ordem + ", p.id", ProdutoLoja.class);
        parametros.forEach(consulta::setParameter);
        if (!filtraVariante && filtro.ordem() != FiltroVitrine.Ordem.NOME) {
            consulta.setParameter("ativo", Situacao.ATIVO);
        }
        consulta.setFirstResult((int) pageable.getOffset()).setMaxResults(pageable.getPageSize());
        return new PageImpl<>(consulta.getResultList(), pageable, total);
    }

    /** Facetas sobre a categoria e a busca, sem aplicar os outros filtros (marcar um valor não esconde os demais). */
    public FacetasVitrineResponse facetas(Long lojaId, FiltroVitrine filtro) {
        Map<String, Object> parametros = new HashMap<>();
        String base = base(lojaId, filtro, parametros).replaceFirst("FROM ProdutoLoja p", "FROM VarianteProdutoLoja v JOIN v.produtoLoja p")
                + " AND v.situacao = :ativo";
        parametros.put("ativo", Situacao.ATIVO);

        Query precos = em.createQuery("SELECT MIN(" + PRECO + "), MAX(" + PRECO + ") " + base);
        parametros.forEach(precos::setParameter);
        Object[] faixa = (Object[]) precos.getSingleResult();

        String comAtributos = base.replaceFirst("JOIN v.produtoLoja p", "JOIN v.produtoLoja p JOIN v.valoresAtributos a");
        Query atributos = em.createQuery("SELECT a.atributoCategoria.nome, a.valor, COUNT(DISTINCT p.id) " + comAtributos
                + " GROUP BY a.atributoCategoria.nome, a.valor");
        parametros.forEach(atributos::setParameter);

        Map<String, List<FacetasVitrineResponse.Valor>> porNome = new LinkedHashMap<>();
        Map<String, Map<String, Long>> ordenado = new TreeMap<>();
        for (Object linha : atributos.getResultList()) {
            Object[] l = (Object[]) linha;
            ordenado.computeIfAbsent((String) l[0], k -> new TreeMap<>()).merge((String) l[1], (Long) l[2], Long::sum);
        }
        ordenado.forEach((nome, valores) -> porNome.put(nome, new ArrayList<>(valores.entrySet().stream()
                .map(e -> new FacetasVitrineResponse.Valor(e.getKey(), e.getValue())).toList())));

        return new FacetasVitrineResponse((BigDecimal) faixa[0], (BigDecimal) faixa[1], porNome.entrySet().stream()
                .map(e -> new FacetasVitrineResponse.Atributo(e.getKey(), e.getValue())).toList());
    }

    private String base(Long lojaId, FiltroVitrine filtro, Map<String, Object> parametros) {
        StringBuilder q = new StringBuilder("FROM ProdutoLoja p WHERE p.lojaId = :loja AND p.situacao = :ativoProduto");
        parametros.put("loja", lojaId);
        parametros.put("ativoProduto", Situacao.ATIVO);
        if (filtro.categoriaId() != null) {
            q.append(" AND p.categoriaLoja.id = :categoria");
            parametros.put("categoria", filtro.categoriaId());
        }
        if (filtro.busca() != null && !filtro.busca().isBlank()) {
            q.append(" AND LOWER(p.nome) LIKE :nome");
            parametros.put("nome", "%" + filtro.busca().trim().toLowerCase(Locale.ROOT) + "%");
        }
        return q.toString();
    }
}
