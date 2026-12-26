package br.com.cactusdigital.erp.bi.service;

import br.com.cactusdigital.erp.bi.dto.IndicadoresEstoqueResponse;
import br.com.cactusdigital.erp.bi.dto.MaisVendidoItemResponse;
import br.com.cactusdigital.erp.bi.dto.OrdemMaisVendidos;
import br.com.cactusdigital.erp.bi.dto.PeriodoMaisVendidos;
import br.com.cactusdigital.erp.bi.entity.EstoqueValorSnapshot;
import br.com.cactusdigital.erp.bi.repository.EstoqueValorSnapshotRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/**
 * Giro, cobertura, ruptura, acuracidade, perdas e valorização. Lê o controle-estoque-service com o token do usuário
 * (que o limita à empresa ativa), o CMV do ranking de vendas e a valorização dos snapshots do ETL.
 */
@Service
public class IndicadoresEstoqueService {

    static final int LIMITE_PAGINAS = 25;
    private static final ZoneId ZONA = ZoneId.of("America/Sao_Paulo");
    private static final BigDecimal CEM = BigDecimal.valueOf(100);

    private final RestClient estoque;
    private final MaisVendidosService vendas;
    private final EstoqueValorSnapshotRepository snapshots;
    private final JdbcTemplate cadastro;

    public IndicadoresEstoqueService(@Value("${cactus.clients.controle-estoque-service.base-url}") String baseUrl,
            MaisVendidosService vendas, EstoqueValorSnapshotRepository snapshots, JdbcTemplate cadastroJdbcTemplate) {
        this.estoque = RestClient.create(baseUrl);
        this.vendas = vendas;
        this.snapshots = snapshots;
        this.cadastro = cadastroJdbcTemplate;
    }

    record Deposito(Long id) {
    }

    record Previsao(Long produtoId, Integer diasAteRuptura, LocalDate dataRuptura, String confianca) {
    }

    record Pagina<T>(List<T> conteudo, int totalPaginas) {
    }

    record Inventario(String situacao, Instant dataFechamento, List<Item> itens) {
    }

    record Item(BigDecimal quantidadeContada, BigDecimal quantidadeDivergencia) {
    }

    record Movimento(String tipoMovimento, BigDecimal quantidade, BigDecimal custoUnitario, Instant dataMovimento) {
    }

    record Contagem(int itens, int certos) {
    }

    record Perdas(int movimentos, BigDecimal quantidade, BigDecimal valor, int semCusto) {
    }

    public IndicadoresEstoqueResponse consultar(Long empresaId, PeriodoMaisVendidos periodo, LocalDate data,
            boolean comCusto, String token) {
        Instant de = vendas.janelaDe(periodo);
        LocalDate inicio = LocalDate.ofInstant(de, ZONA);
        LocalDate hoje = LocalDate.now(ZONA);

        List<Long> depositos = ler(token, new ParameterizedTypeReference<List<Deposito>>() {
        }, "/api/v1/depositos/empresa/{e}/ativos", empresaId).stream().map(Deposito::id).toList();
        List<Previsao> previsoes = ler(token, new ParameterizedTypeReference<List<Previsao>>() {
        }, "/api/v1/insights/ruptura?empresaId={e}", empresaId);

        boolean truncado = false;
        List<Inventario> inventarios = new ArrayList<>();
        List<Movimento> movimentos = new ArrayList<>();
        for (Long deposito : depositos) {
            Pagina<Inventario> pagina = ler(token, new ParameterizedTypeReference<Pagina<Inventario>>() {
            }, "/api/v1/inventarios?depositoId={d}&size=100&sort=dataAbertura,desc", deposito);
            inventarios.addAll(pagina.conteudo());
            truncado |= pagina.totalPaginas() > 1;

            for (int p = 0; p < LIMITE_PAGINAS; p++) {
                Pagina<Movimento> lote = ler(token, new ParameterizedTypeReference<Pagina<Movimento>>() {
                }, "/api/v1/movimentos?depositoId={d}&page={p}&size=200&sort=dataMovimento,desc", deposito, p);
                movimentos.addAll(lote.conteudo());
                if (p + 1 >= lote.totalPaginas() || lote.conteudo().isEmpty()
                        || lote.conteudo().getLast().dataMovimento().isBefore(de)) {
                    break;
                }
                truncado |= p + 1 == LIMITE_PAGINAS;
            }
        }

        BigDecimal cmv = null;
        int semCusto = 0;
        BigDecimal estoqueMedio = null;
        int dias = 0;
        LocalDate dataValorizacao = null;
        BigDecimal valorEstoque = null;
        if (comCusto) {
            List<MaisVendidoItemResponse> itens =
                    vendas.ranking(periodo, empresaId, null, OrdemMaisVendidos.FATURAMENTO, true).itens();
            semCusto = (int) itens.stream().filter(i -> i.margem() == null).count();
            cmv = itens.stream().filter(i -> i.margem() != null).map(i -> i.valor().subtract(i.margem()))
                    .reduce(BigDecimal::add).orElse(null);
            if (!depositos.isEmpty()) {
                List<Object[]> totais = snapshots.totaisPorData(depositos, inicio, hoje);
                dias = totais.size();
                estoqueMedio = media(totais.stream().map(t -> (BigDecimal) t[1]).toList());
                dataValorizacao = snapshots
                        .findFirstByDepositoIdInAndDataReferenciaLessThanEqualOrderByDataReferenciaDesc(depositos,
                                data != null ? data : hoje)
                        .map(EstoqueValorSnapshot::getDataReferencia).orElse(null);
                if (dataValorizacao != null) {
                    valorEstoque = snapshots.totaisPorData(depositos, dataValorizacao, dataValorizacao).stream()
                            .map(t -> (BigDecimal) t[1]).findFirst().orElse(null);
                }
            }
        }

        Contagem contagem = contar(inventarios, de);
        Perdas perdas = perdas(movimentos, de);
        List<Previsao> emRisco = previsoes.stream()
                .filter(p -> p.diasAteRuptura() != null && p.diasAteRuptura() <= 7).toList();
        int zerados = (int) emRisco.stream().filter(p -> p.diasAteRuptura() <= 0).count();
        Map<Long, String> nomes = nomes(emRisco.stream().limit(100).map(Previsao::produtoId).toList());

        return new IndicadoresEstoqueResponse(inicio, hoje, comCusto, truncado, dinheiro(cmv), semCusto,
                dinheiro(estoqueMedio), dias, giro(cmv, estoqueMedio),
                cobertura(estoqueMedio, cmv, ChronoUnit.DAYS.between(inicio, hoje) + 1),
                dataValorizacao, dinheiro(valorEstoque),
                previsoes.size(), zerados, emRisco.size(), percentual(zerados, previsoes.size()),
                contagem.itens(), percentual(contagem.certos(), contagem.itens()),
                perdas.movimentos(), perdas.quantidade(), comCusto ? dinheiro(perdas.valor()) : null,
                comCusto ? perdas.semCusto() : 0,
                emRisco.stream().limit(100).map(p -> new IndicadoresEstoqueResponse.Ruptura(p.produtoId(),
                        nomes.getOrDefault(p.produtoId(), "Produto #" + p.produtoId()), p.diasAteRuptura(),
                        p.dataRuptura(), p.confianca())).toList());
    }

    private <T> T ler(String token, ParameterizedTypeReference<T> tipo, String uri, Object... variaveis) {
        return estoque.get().uri(uri, variaveis).header(HttpHeaders.AUTHORIZATION, token).retrieve().body(tipo);
    }

    static BigDecimal media(List<BigDecimal> valores) {
        return valores.isEmpty() ? null : valores.stream().reduce(BigDecimal.ZERO, BigDecimal::add)
                .divide(BigDecimal.valueOf(valores.size()), 6, RoundingMode.HALF_UP);
    }

    static BigDecimal giro(BigDecimal cmv, BigDecimal estoqueMedio) {
        return cmv == null || estoqueMedio == null || estoqueMedio.signum() <= 0 ? null
                : cmv.divide(estoqueMedio, 2, RoundingMode.HALF_UP);
    }

    static BigDecimal cobertura(BigDecimal estoqueMedio, BigDecimal cmv, long diasDoPeriodo) {
        return cmv == null || estoqueMedio == null || cmv.signum() <= 0 ? null
                : estoqueMedio.multiply(BigDecimal.valueOf(diasDoPeriodo)).divide(cmv, 1, RoundingMode.HALF_UP);
    }

    static Contagem contar(List<Inventario> inventarios, Instant de) {
        List<Item> itens = inventarios.stream()
                .filter(i -> "FINALIZADO".equals(i.situacao()) && i.dataFechamento() != null
                        && !i.dataFechamento().isBefore(de))
                .flatMap(i -> i.itens().stream()).filter(i -> i.quantidadeContada() != null).toList();
        int certos = (int) itens.stream()
                .filter(i -> i.quantidadeDivergencia() != null && i.quantidadeDivergencia().signum() == 0).count();
        return new Contagem(itens.size(), certos);
    }

    static Perdas perdas(List<Movimento> movimentos, Instant de) {
        List<Movimento> perdas = movimentos.stream()
                .filter(m -> "PERDA".equals(m.tipoMovimento()) && !m.dataMovimento().isBefore(de)).toList();
        BigDecimal quantidade = perdas.stream().map(Movimento::quantidade).reduce(BigDecimal.ZERO, BigDecimal::add);
        int semCusto = (int) perdas.stream().filter(m -> m.custoUnitario() == null).count();
        // nenhum movimento com custo: valor desconhecido, não zero
        BigDecimal valor = !perdas.isEmpty() && semCusto == perdas.size() ? null
                : perdas.stream().filter(m -> m.custoUnitario() != null)
                        .map(m -> m.quantidade().multiply(m.custoUnitario())).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new Perdas(perdas.size(), quantidade, valor, semCusto);
    }

    private static BigDecimal percentual(int parte, int todo) {
        return todo == 0 ? null : BigDecimal.valueOf(parte).multiply(CEM).divide(BigDecimal.valueOf(todo), 2,
                RoundingMode.HALF_UP);
    }

    private static BigDecimal dinheiro(BigDecimal valor) {
        return valor == null ? null : valor.setScale(2, RoundingMode.HALF_UP);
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
