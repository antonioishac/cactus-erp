package br.com.cactusdigital.erp.bi.service;

import br.com.cactusdigital.erp.bi.dto.IndicadoresProducaoResponse;
import br.com.cactusdigital.erp.bi.dto.MaisVendidoItemResponse;
import br.com.cactusdigital.erp.bi.dto.OrdemMaisVendidos;
import br.com.cactusdigital.erp.bi.dto.PeriodoMaisVendidos;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/**
 * Produção do período (pelos apontamentos concluídos) lida da API do producao-service; CMV e margem vêm do ranking de
 * vendas (custo médio atual). Sem endpoint agregado no produtor, é uma chamada por ordem (ver BACKLOG).
 */
@Service
public class IndicadoresProducaoService {

    static final int LIMITE_ORDENS = 500;
    private static final BigDecimal CEM = BigDecimal.valueOf(100);

    private final RestClient producao;
    private final MaisVendidosService vendas;
    private final JdbcTemplate cadastro;

    public IndicadoresProducaoService(RestClient producaoRestClient, MaisVendidosService vendas,
            JdbcTemplate cadastroJdbcTemplate) {
        this.producao = producaoRestClient;
        this.vendas = vendas;
        this.cadastro = cadastroJdbcTemplate;
    }

    record Pagina(List<Ordem> content, int totalPages) {
    }

    record Ordem(Long id, Long produtoId, BigDecimal quantidadeProduzida, BigDecimal quantidadeRefugo,
            List<Apontamento> apontamentos, Custo custo) {
    }

    record Apontamento(BigDecimal quantidadeBoa, BigDecimal quantidadeRefugo, BigDecimal custoMaterial,
            BigDecimal custoOperacao, String situacao, Instant dataCriacao) {
    }

    record Custo(BigDecimal previstoUnitario) {
    }

    /** {@code comparado}: custo real só das ordens com previsão, para o desvio não misturar as sem previsão. */
    record Soma(BigDecimal boa, BigDecimal refugo, BigDecimal real, BigDecimal previsto, BigDecimal comparado) {
        static final Soma ZERO = new Soma(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);

        Soma mais(Soma o) {
            return new Soma(boa.add(o.boa), refugo.add(o.refugo), real.add(o.real), previsto.add(o.previsto),
                    comparado.add(o.comparado));
        }
    }

    public IndicadoresProducaoResponse consultar(Long empresaId, PeriodoMaisVendidos periodo, boolean comCusto, String token) {
        var venda = vendas.ranking(periodo, empresaId, null, OrdemMaisVendidos.FATURAMENTO, comCusto);
        Instant de = vendas.janelaDe(periodo);

        List<Ordem> ordens = new ArrayList<>();
        boolean truncado = false;
        for (int pagina = 0, total = 1; pagina < total && !truncado; pagina++) {
            Pagina resposta = ler(token, Pagina.class, "/api/v1/ordens?empresaId={e}&page={p}&size=100", empresaId, pagina);
            total = resposta.totalPages();
            for (Ordem resumo : resposta.content()) {
                if (resumo.quantidadeProduzida().signum() == 0 && resumo.quantidadeRefugo().signum() == 0) {
                    continue;
                }
                if (ordens.size() == LIMITE_ORDENS) {
                    truncado = true;
                    break;
                }
                ordens.add(ler(token, Ordem.class, "/api/v1/ordens/{id}", resumo.id()));
            }
        }
        return montar(venda, somar(ordens, de), comCusto, truncado);
    }

    private <T> T ler(String token, Class<T> tipo, String uri, Object... variaveis) {
        return producao.get().uri(uri, variaveis).header(HttpHeaders.AUTHORIZATION, token).retrieve().body(tipo);
    }

    static Map<Long, Soma> somar(List<Ordem> ordens, Instant de) {
        Map<Long, Soma> somas = new HashMap<>();
        for (Ordem ordem : ordens) {
            BigDecimal unitario = ordem.custo() != null ? ordem.custo().previstoUnitario() : null;
            for (Apontamento a : ordem.apontamentos()) {
                if (!"CONCLUIDO".equals(a.situacao()) || a.dataCriacao().isBefore(de)) {
                    continue;
                }
                BigDecimal real = zero(a.custoMaterial()).add(zero(a.custoOperacao()));
                somas.merge(ordem.produtoId(), new Soma(a.quantidadeBoa(), zero(a.quantidadeRefugo()), real,
                        unitario != null ? unitario.multiply(a.quantidadeBoa()) : BigDecimal.ZERO,
                        unitario != null ? real : BigDecimal.ZERO), Soma::mais);
            }
        }
        return somas;
    }

    private IndicadoresProducaoResponse montar(MaisVendidosService.Resultado venda, Map<Long, Soma> somas, boolean comCusto,
            boolean truncado) {
        Map<Long, MaisVendidoItemResponse> vendidos = venda.itens().stream()
                .collect(Collectors.toMap(MaisVendidoItemResponse::produtoId, Function.identity()));
        Map<Long, String> nomes = nomes(somas.keySet().stream().toList());
        List<IndicadoresProducaoResponse.Produto> produtos = somas.entrySet().stream().map(e -> {
            Soma s = e.getValue();
            MaisVendidoItemResponse v = vendidos.get(e.getKey());
            BigDecimal margem = comCusto && v != null ? v.margem() : null;
            return new IndicadoresProducaoResponse.Produto(e.getKey(),
                    nomes.getOrDefault(e.getKey(), "Produto #" + e.getKey()), s.boa(), s.refugo(), rendimento(s),
                    comCusto ? s.previsto().setScale(2, RoundingMode.HALF_UP) : null,
                    comCusto ? s.real().setScale(2, RoundingMode.HALF_UP) : null, comCusto ? desvio(s) : null,
                    v != null ? v.valor() : null, margem != null ? v.valor().subtract(margem) : null, margem,
                    margem != null ? v.margemPercentual() : null);
        }).sorted(Comparator.comparing(IndicadoresProducaoResponse.Produto::quantidadeBoa).reversed()).toList();
        Soma total = somas.values().stream().reduce(Soma.ZERO, Soma::mais);
        BigDecimal cmv = comCusto ? venda.itens().stream().filter(i -> i.margem() != null)
                .map(i -> i.valor().subtract(i.margem())).reduce(BigDecimal.ZERO, BigDecimal::add) : null;
        return new IndicadoresProducaoResponse(venda.atual().inicio(), venda.atual().fim(), comCusto, truncado, total.boa(),
                total.refugo(), rendimento(total), comCusto ? total.real().setScale(2, RoundingMode.HALF_UP) : null,
                comCusto ? desvio(total) : null, cmv, produtos);
    }

    private static BigDecimal rendimento(Soma s) {
        return percentual(s.boa(), s.boa().add(s.refugo()));
    }

    private static BigDecimal desvio(Soma s) {
        return percentual(s.comparado().subtract(s.previsto()), s.previsto());
    }

    private static BigDecimal percentual(BigDecimal parte, BigDecimal todo) {
        return todo.signum() == 0 ? null : parte.multiply(CEM).divide(todo, 2, RoundingMode.HALF_UP);
    }

    private static BigDecimal zero(BigDecimal valor) {
        return valor != null ? valor : BigDecimal.ZERO;
    }

    private Map<Long, String> nomes(List<Long> ids) {
        Map<Long, String> nomes = new HashMap<>();
        if (!ids.isEmpty()) {
            cadastro.query("SELECT id, nome FROM produto WHERE id IN (" + String.join(",", Collections.nCopies(ids.size(), "?"))
                    + ")", (RowCallbackHandler) rs -> nomes.put(rs.getLong("id"), rs.getString("nome")), ids.toArray());
        }
        return nomes;
    }
}
