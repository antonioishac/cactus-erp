package br.com.cactusdigital.erp.bi.service;

import br.com.cactusdigital.erp.bi.dto.IndicadoresProducaoResponse;
import br.com.cactusdigital.erp.bi.dto.MaisVendidoItemResponse;
import br.com.cactusdigital.erp.bi.dto.OrdemMaisVendidos;
import br.com.cactusdigital.erp.bi.dto.PeriodoMaisVendidos;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

/**
 * Produção do período (pelos apontamentos concluídos) lida da API do producao-service; CMV e margem vêm do ranking de
 * vendas (custo médio atual).
 */
@Slf4j
@Service
public class IndicadoresProducaoService {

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

    record Linha(Long produtoId, BigDecimal boa, BigDecimal refugo, BigDecimal real, BigDecimal previsto,
            BigDecimal comparado) {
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
        List<Linha> linhas;
        try {
            linhas = producao.get()
                    .uri("/api/v1/ordens/producao-por-produto?empresaId={e}&desde={d}", empresaId,
                            vendas.janelaDe(periodo).toString())
                    .header(HttpHeaders.AUTHORIZATION, token).retrieve()
                    .body(new ParameterizedTypeReference<List<Linha>>() {
                    });
        } catch (ResourceAccessException | HttpServerErrorException e) {
            log.warn("producao-service indisponível: {}", e.getMessage());
            return indisponivel(venda, comCusto);
        }
        return montar(venda, somar(linhas), comCusto);
    }

    private static IndicadoresProducaoResponse indisponivel(MaisVendidosService.Resultado venda, boolean comCusto) {
        return new IndicadoresProducaoResponse(venda.atual().inicio(), venda.atual().fim(), comCusto, false, null, null,
                null, null, null, cmv(venda, comCusto), List.of(),
                "Serviço de produção indisponível: os números de produção não puderam ser lidos.");
    }

    private static BigDecimal cmv(MaisVendidosService.Resultado venda, boolean comCusto) {
        return comCusto ? venda.itens().stream().filter(i -> i.margem() != null)
                .map(i -> i.valor().subtract(i.margem())).reduce(BigDecimal.ZERO, BigDecimal::add) : null;
    }

    static Map<Long, Soma> somar(List<Linha> linhas) {
        return linhas.stream().collect(Collectors.toMap(Linha::produtoId, l -> new Soma(zero(l.boa()), zero(l.refugo()),
                zero(l.real()), zero(l.previsto()), zero(l.comparado()))));
    }

    private IndicadoresProducaoResponse montar(MaisVendidosService.Resultado venda, Map<Long, Soma> somas, boolean comCusto) {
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
        return new IndicadoresProducaoResponse(venda.atual().inicio(), venda.atual().fim(), comCusto, false, total.boa(),
                total.refugo(), rendimento(total), comCusto ? total.real().setScale(2, RoundingMode.HALF_UP) : null,
                comCusto ? desvio(total) : null, cmv(venda, comCusto), produtos, null);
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
