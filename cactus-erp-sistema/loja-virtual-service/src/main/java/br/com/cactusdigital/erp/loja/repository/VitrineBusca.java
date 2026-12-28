package br.com.cactusdigital.erp.loja.repository;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.loja.dto.FacetasVitrineResponse;
import br.com.cactusdigital.erp.loja.dto.FiltroVitrine;
import br.com.cactusdigital.erp.loja.entity.Loja;
import br.com.cactusdigital.erp.loja.entity.ProdutoLoja;
import br.com.cactusdigital.erp.loja.entity.SituacaoPedido;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import br.com.cactusdigital.erp.loja.entity.OfertaLoja;
import br.com.cactusdigital.erp.loja.service.OfertaService;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

/**
 * Busca e facetas da vitrine. Só o que varia é concatenado; os valores vão sempre como parâmetro. A comparação de
 * texto é insensível a acento e maiúscula porque as colunas usam a collation {@code utf8mb4_0900_ai_ci}.
 */
@Repository
public class VitrineBusca {

    /** Situações de pedido que contam como venda para "mais vendidos". */
    public static final List<SituacaoPedido> VENDAS = List.of(
            SituacaoPedido.PAGO, SituacaoPedido.EM_SEPARACAO, SituacaoPedido.ENVIADO, SituacaoPedido.ENTREGUE);

    private static final String VENDIDOS = "(SELECT COALESCE(SUM(i.quantidade), 0) FROM ItemPedido i WHERE i.pedido.situacao IN :vendas "
            + "AND i.varianteProdutoLojaId IN (SELECT vv.id FROM VarianteProdutoLoja vv WHERE vv.produtoLoja = p))";
    private static final String NOTA_MEDIA = "(SELECT COALESCE(AVG(a.nota), 0) FROM AvaliacaoProduto a WHERE a.produtoLojaId = p.id AND a.oculta = false)";
    private static final String TOTAL_NOTAS = "(SELECT COUNT(a2) FROM AvaliacaoProduto a2 WHERE a2.produtoLojaId = p.id AND a2.oculta = false)";
    private static final Pattern ESPACOS = Pattern.compile("\\s+");

    private final EntityManager em;

    private final OfertaService ofertas;

    public VitrineBusca(EntityManager em, OfertaService ofertas) {
        this.em = em;
        this.ofertas = ofertas;
    }

    /**
     * Preço em vigor da variante {@code v} do produto {@code p}: o promocional ou o do horário, o que for menor (mesma
     * regra de {@link OfertaService#promocional}). Só números do banco são concatenados.
     */
    private static String preco(String v, List<OfertaLoja> horarios) {
        String preco = "COALESCE(" + v + ".precoPromocional, " + v + ".precoVenda)";
        for (OfertaLoja o : horarios) {
            String noHorario = "ROUND(" + v + ".precoVenda * " + BigDecimal.valueOf(100).subtract(o.getDescontoPercentual())
                    .movePointLeft(2).toPlainString() + "BD, 2)";
            List<String> escopo = new ArrayList<>();
            if (o.getProdutoLojaId() != null) {
                escopo.add("p.id = " + o.getProdutoLojaId().longValue());
            }
            if (o.getCategoriaLojaId() != null) {
                escopo.add("p.categoriaLoja.id = " + o.getCategoriaLojaId().longValue());
            }
            if (!escopo.isEmpty()) {
                noHorario = "CASE WHEN " + String.join(" AND ", escopo) + " THEN " + noHorario + " ELSE " + v + ".precoVenda END";
            }
            // o preço cheio nunca é menor que o promocional, então serve de neutro fora do escopo
            preco = "LEAST(" + preco + ", " + noHorario + ")";
        }
        return preco;
    }

    private static String precoMinimoDoProduto(List<OfertaLoja> horarios) {
        return "(SELECT MIN(" + preco("o", horarios) + ") FROM VarianteProdutoLoja o WHERE o.produtoLoja = p AND o.situacao = :ativo)";
    }

    public Page<ProdutoLoja> buscar(Long lojaId, FiltroVitrine filtro, Pageable pageable) {
        Map<String, Object> parametros = new HashMap<>();
        List<OfertaLoja> horarios = ofertas.horariosVigentes(lojaId);
        String preco = preco("v", horarios);
        StringBuilder where = new StringBuilder(base(lojaId, filtro, parametros, true));
        BigDecimal limiteGratis = limiteFreteGratis(lojaId);
        if (filtro.notaMinima() != null) {
            where.append(" AND ").append(NOTA_MEDIA).append(" >= :notaMin AND ").append(TOTAL_NOTAS).append(" > 0");
            parametros.put("notaMin", filtro.notaMinima().doubleValue());
        }
        if (filtro.somenteFreteGratis()) {
            // Sem limite configurado não há produto com frete grátis.
            where.append(" AND ").append(limiteGratis == null ? "1 = 0" : precoMinimoDoProduto(horarios) + " >= :limiteGratis");
            if (limiteGratis != null) {
                parametros.put("limiteGratis", limiteGratis);
            }
        }
        StringBuilder variante = new StringBuilder();
        if (filtro.precoMinimo() != null) {
            variante.append(" AND ").append(preco).append(" >= :min");
            parametros.put("min", filtro.precoMinimo());
        }
        if (filtro.precoMaximo() != null) {
            variante.append(" AND ").append(preco).append(" <= :max");
            parametros.put("max", filtro.precoMaximo());
        }
        if (filtro.somenteDisponiveis()) {
            variante.append(" AND v.estoqueQuantidade > v.estoqueReservado");
        }
        if (filtro.somentePromocao()) {
            variante.append(" AND ").append(preco).append(" < v.precoVenda");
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
        if (!variante.isEmpty()) {
            where.append(" AND EXISTS (SELECT 1 FROM VarianteProdutoLoja v WHERE v.produtoLoja = p AND v.situacao = :ativo")
                    .append(variante).append(")");
        }
        parametros.put("ativo", Situacao.ATIVO);
        parametros.put("vendas", VENDAS);

        String jpqlContagem = "SELECT COUNT(p) " + where;
        Query contagem = em.createQuery(jpqlContagem);
        aplicar(contagem, jpqlContagem, parametros);
        long total = (Long) contagem.getSingleResult();

        String jpql = "SELECT p " + where + " ORDER BY " + ordem(filtro, parametros, horarios);
        var consulta = em.createQuery(jpql, ProdutoLoja.class);
        aplicar(consulta, jpql, parametros);
        consulta.setFirstResult((int) pageable.getOffset()).setMaxResults(pageable.getPageSize());
        return new PageImpl<>(consulta.getResultList(), pageable, total);
    }

    private String ordem(FiltroVitrine filtro, Map<String, Object> parametros, List<OfertaLoja> horarios) {
        String ordem = switch (filtro.ordem()) {
            case NOME -> "p.nome ASC";
            case MENOR_PRECO -> precoMinimoDoProduto(horarios) + " ASC, p.nome ASC";
            case MAIOR_PRECO -> precoMinimoDoProduto(horarios) + " DESC, p.nome ASC";
            case MAIS_VENDIDOS -> VENDIDOS + " DESC, p.nome ASC";
            case MELHOR_AVALIADOS -> NOTA_MEDIA + " DESC, " + TOTAL_NOTAS + " DESC, p.nome ASC";
            case LANCAMENTOS -> "p.dataCriacao DESC";
            case MAIOR_DESCONTO -> "(SELECT COALESCE(MAX((o.precoVenda - " + preco("o", horarios) + ") / o.precoVenda), 0) "
                    + "FROM VarianteProdutoLoja o WHERE o.produtoLoja = p AND o.situacao = :ativo) DESC, p.nome ASC";
            case RELEVANCIA -> {
                String termo = primeiroTermo(filtro.busca());
                if (termo == null) {
                    yield VENDIDOS + " DESC, p.nome ASC";
                }
                parametros.put("inicio", escapar(termo) + "%");
                parametros.put("contem", "%" + escapar(termo) + "%");
                yield "CASE WHEN p.nome LIKE :inicio THEN 0 WHEN p.nome LIKE :contem THEN 1 ELSE 2 END ASC, "
                        + VENDIDOS + " DESC, p.nome ASC";
            }
        };
        return ordem + ", p.id DESC";
    }

    /** Facetas sobre as categorias e a busca, sem aplicar os outros filtros (marcar um valor não esconde os demais). */
    public FacetasVitrineResponse facetas(Long lojaId, FiltroVitrine filtro) {
        Map<String, Object> parametros = new HashMap<>();
        String semCategoria = base(lojaId, FiltroVitrine.universo(null, filtro.busca()), parametros, false);
        String comCategoria = base(lojaId, FiltroVitrine.universo(filtro.categorias(), filtro.busca()), parametros, false);
        parametros.put("ativo", Situacao.ATIVO);
        parametros.put("ativoCat", Situacao.ATIVO);
        String sobreVariantes = comCategoria.replaceFirst("FROM ProdutoLoja p", "FROM VarianteProdutoLoja v JOIN v.produtoLoja p")
                + " AND v.situacao = :ativo";

        List<OfertaLoja> horarios = ofertas.horariosVigentes(lojaId);
        String preco = preco("v", horarios);
        String jpqlPrecos = "SELECT MIN(" + preco + "), MAX(" + preco + ") " + sobreVariantes;
        Query precos = em.createQuery(jpqlPrecos);
        aplicar(precos, jpqlPrecos, parametros);
        Object[] faixa = (Object[]) precos.getSingleResult();

        String comAtributos = sobreVariantes.replaceFirst("JOIN v.produtoLoja p", "JOIN v.produtoLoja p JOIN v.valoresAtributos a");
        String jpqlAtributos = "SELECT a.atributoCategoria.nome, a.valor, COUNT(DISTINCT p.id) " + comAtributos
                + " GROUP BY a.atributoCategoria.nome, a.valor";
        Query atributos = em.createQuery(jpqlAtributos);
        aplicar(atributos, jpqlAtributos, parametros);
        Map<String, Map<String, Long>> ordenado = new TreeMap<>();
        for (Object linha : atributos.getResultList()) {
            Object[] l = (Object[]) linha;
            ordenado.computeIfAbsent((String) l[0], k -> new TreeMap<>()).merge((String) l[1], (Long) l[2], Long::sum);
        }
        List<FacetasVitrineResponse.Atributo> listaAtributos = ordenado.entrySet().stream()
                .map(e -> new FacetasVitrineResponse.Atributo(e.getKey(), e.getValue().entrySet().stream()
                        .map(v -> new FacetasVitrineResponse.Valor(v.getKey(), v.getValue())).toList()))
                .toList();

        long totalProdutos = contar("SELECT COUNT(p) " + comCategoria, parametros);
        long promocao = contar("SELECT COUNT(DISTINCT p.id) " + sobreVariantes + " AND " + preco + " < v.precoVenda", parametros);
        long disponiveis = contar("SELECT COUNT(DISTINCT p.id) " + sobreVariantes
                + " AND v.estoqueQuantidade > v.estoqueReservado", parametros);
        BigDecimal limite = limiteFreteGratis(lojaId);
        long gratis = limite == null ? 0 : contar("SELECT COUNT(p) " + comCategoria + " AND " + precoMinimoDoProduto(horarios)
                + " >= :limiteGratis", with(parametros, "limiteGratis", limite));

        String jpqlMarcas = "SELECT p.marca, COUNT(p) " + comCategoria + " AND p.marca IS NOT NULL GROUP BY p.marca ORDER BY COUNT(p) DESC, p.marca";
        Query marcasQ = em.createQuery(jpqlMarcas);
        aplicar(marcasQ, jpqlMarcas, parametros);
        List<FacetasVitrineResponse.Valor> marcas = new ArrayList<>();
        for (Object linha : marcasQ.getResultList()) {
            Object[] l = (Object[]) linha;
            marcas.add(new FacetasVitrineResponse.Valor((String) l[0], (Long) l[1]));
        }

        String jpqlNotas = "SELECT a.produtoLojaId, AVG(a.nota) FROM AvaliacaoProduto a WHERE a.oculta = false AND a.produtoLojaId IN "
                + "(SELECT p.id " + comCategoria + ") GROUP BY a.produtoLojaId";
        Query notasQ = em.createQuery(jpqlNotas);
        aplicar(notasQ, jpqlNotas, parametros);
        long[] acima = new long[6];
        for (Object linha : notasQ.getResultList()) {
            double media = ((Number) ((Object[]) linha)[1]).doubleValue();
            for (int n = 1; n <= 4; n++) {
                if (media >= n) {
                    acima[n]++;
                }
            }
        }
        List<FacetasVitrineResponse.Nota> notas = List.of(4, 3, 2, 1).stream()
                .map(n -> new FacetasVitrineResponse.Nota(n, acima[n])).toList();

        return new FacetasVitrineResponse((BigDecimal) faixa[0], (BigDecimal) faixa[1], listaAtributos, totalProdutos,
                categorias(lojaId, semCategoria, parametros), marcas, notas, promocao, gratis, disponiveis);
    }

    /** Contagem por categoria; a categoria-pai soma os produtos das filhas. Só categorias ativas com produto. */
    private List<FacetasVitrineResponse.Categoria> categorias(Long lojaId, String semCategoria, Map<String, Object> parametros) {
        String jpql = "SELECT p.categoriaLoja.id, COUNT(p) " + semCategoria + " GROUP BY p.categoriaLoja.id";
        Query q = em.createQuery(jpql);
        aplicar(q, jpql, parametros);
        Map<Long, Long> diretos = new HashMap<>();
        for (Object linha : q.getResultList()) {
            Object[] l = (Object[]) linha;
            diretos.put((Long) l[0], (Long) l[1]);
        }
        Query cats = em.createQuery("SELECT c.id, c.nome, c.categoriaPai.id FROM CategoriaLoja c WHERE c.lojaId = :l AND c.situacao = :ativoCat "
                + "ORDER BY c.ordem, c.nome");
        cats.setParameter("l", lojaId).setParameter("ativoCat", Situacao.ATIVO);
        Map<Long, Long> total = new LinkedHashMap<>();
        Map<Long, String> nomes = new HashMap<>();
        Map<Long, Long> paiDe = new HashMap<>();
        for (Object linha : cats.getResultList()) {
            Object[] l = (Object[]) linha;
            total.put((Long) l[0], diretos.getOrDefault((Long) l[0], 0L));
            nomes.put((Long) l[0], (String) l[1]);
            paiDe.put((Long) l[0], (Long) l[2]);
        }
        for (var e : diretos.entrySet()) {
            Long pai = paiDe.get(e.getKey());
            for (int nivel = 0; pai != null && total.containsKey(pai) && nivel < 20; nivel++) {
                total.merge(pai, e.getValue(), Long::sum);
                pai = paiDe.get(pai);
            }
        }
        return total.entrySet().stream().filter(e -> e.getValue() > 0)
                .map(e -> new FacetasVitrineResponse.Categoria(e.getKey(), nomes.get(e.getKey()), e.getValue())).toList();
    }

    private long contar(String jpql, Map<String, Object> parametros) {
        Query q = em.createQuery(jpql);
        aplicar(q, jpql, parametros);
        return ((Number) q.getSingleResult()).longValue();
    }

    private static Map<String, Object> with(Map<String, Object> base, String chave, Object valor) {
        Map<String, Object> copia = new HashMap<>(base);
        copia.put(chave, valor);
        return copia;
    }

    private BigDecimal limiteFreteGratis(Long lojaId) {
        Loja loja = em.find(Loja.class, lojaId);
        return loja == null ? null : loja.getFreteGratisAcima();
    }

    /** Parte comum: loja, ativo, categorias (com filhas), busca por termos e marcas. */
    private String base(Long lojaId, FiltroVitrine filtro, Map<String, Object> parametros, boolean comMarcas) {
        StringBuilder q = new StringBuilder("FROM ProdutoLoja p WHERE p.lojaId = :loja AND p.situacao = :ativoProduto");
        parametros.put("loja", lojaId);
        parametros.put("ativoProduto", Situacao.ATIVO);
        if (filtro.categorias() != null && !filtro.categorias().isEmpty()) {
            q.append(" AND p.categoriaLoja.id IN :cats");
            parametros.put("cats", comDescendentes(lojaId, filtro.categorias()));
        }
        int t = 0;
        for (String termo : termos(filtro.busca())) {
            q.append(" AND (p.nome LIKE :t").append(t).append(" OR p.marca LIKE :t").append(t)
                    .append(" OR p.categoriaLoja.nome LIKE :t").append(t).append(")");
            parametros.put("t" + t, "%" + escapar(termo) + "%");
            t++;
        }
        if (comMarcas && filtro.marcas() != null && !filtro.marcas().isEmpty()) {
            q.append(" AND p.marca IN :marcas");
            parametros.put("marcas", filtro.marcas());
        }
        return q.toString();
    }

    /** As categorias pedidas mais todas as descendentes, em qualquer profundidade. */
    private List<Long> comDescendentes(Long lojaId, List<Long> raizes) {
        Map<Long, List<Long>> filhas = new HashMap<>();
        for (Object linha : em.createQuery("SELECT c.id, c.categoriaPai.id FROM CategoriaLoja c WHERE c.lojaId = :l AND c.categoriaPai IS NOT NULL")
                .setParameter("l", lojaId).getResultList()) {
            Object[] l = (Object[]) linha;
            filhas.computeIfAbsent((Long) l[1], k -> new ArrayList<>()).add((Long) l[0]);
        }
        java.util.Set<Long> todas = new java.util.LinkedHashSet<>(raizes);
        java.util.ArrayDeque<Long> fila = new java.util.ArrayDeque<>(raizes);
        while (!fila.isEmpty()) {
            for (Long filha : filhas.getOrDefault(fila.poll(), List.of())) {
                if (todas.add(filha)) {
                    fila.add(filha);
                }
            }
        }
        return new ArrayList<>(todas);
    }

    /** Termos da busca (até 6), minúsculos; cada um precisa casar em nome, marca ou categoria. */
    static List<String> termos(String busca) {
        if (busca == null || busca.isBlank()) {
            return List.of();
        }
        return List.of(ESPACOS.split(busca.trim().toLowerCase(Locale.ROOT))).stream().limit(6).toList();
    }

    private static String primeiroTermo(String busca) {
        List<String> t = termos(busca);
        return t.isEmpty() ? null : t.get(0);
    }

    /** Neutraliza os curingas do LIKE vindos do usuário. */
    static String escapar(String termo) {
        return termo.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    /** Só liga os parâmetros que o texto realmente usa (o Hibernate rejeita parâmetro sobrando). */
    private static void aplicar(Query q, String jpql, Map<String, Object> parametros) {
        parametros.forEach((nome, valor) -> {
            if (Pattern.compile(":" + nome + "\\b").matcher(jpql).find()) {
                q.setParameter(nome, valor);
            }
        });
    }
}
