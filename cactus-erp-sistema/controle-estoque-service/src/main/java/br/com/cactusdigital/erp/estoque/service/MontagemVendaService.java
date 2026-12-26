package br.com.cactusdigital.erp.estoque.service;

import br.com.cactusdigital.erp.common.security.EscopoEmpresa;
import br.com.cactusdigital.erp.estoque.dto.ComposicaoVendaRequest;
import br.com.cactusdigital.erp.estoque.entity.OrigemMovimentoEstoque;
import br.com.cactusdigital.erp.estoque.repository.ProdutoKitComponenteRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Montagem na venda: o produto composto não tem saldo próprio movimentado; a venda baixa os insumos e o
 * estorno/devolução os devolve. A composição vem da ficha técnica (por empresa) ou, sem ficha, do kit.
 */
@Service
@RequiredArgsConstructor
public class MontagemVendaService {

    private static final int PROFUNDIDADE_MAXIMA = 10;

    private final JdbcClient jdbc;
    private final ProdutoKitComponenteRepository kitRepository;

    @Transactional
    public void substituir(ComposicaoVendaRequest request) {
        EscopoEmpresa.exigir(request.empresaId());
        jdbc.sql("delete from composicao_venda where empresa_id = ? and produto_id = ?")
                .params(request.empresaId(), request.produtoId()).update();
        for (ComposicaoVendaRequest.Item item : request.itens()) {
            jdbc.sql("insert into composicao_venda (empresa_id, produto_id, componente_id, quantidade, versao, "
                    + "vigencia_inicio, vigencia_fim) values (?, ?, ?, ?, ?, ?, ?)")
                    .params(request.empresaId(), request.produtoId(), item.componenteId(), item.quantidade(), item.versao(),
                            Date.valueOf(item.vigenciaInicio()),
                            item.vigenciaFim() == null ? null : Date.valueOf(item.vigenciaFim()))
                    .update();
        }
    }

    /**
     * Insumos a movimentar no lugar do produto, em ordem fixa de id (evita deadlock). Vazio: produto comum.
     * O estorno de uma venda conhecida devolve o que ela de fato consumiu, mesmo que a ficha tenha mudado.
     */
    Map<Long, BigDecimal> insumos(Long empresaId, Long produtoId, BigDecimal quantidade,
            OrigemMovimentoEstoque origem, Long origemId) {
        OrigemMovimentoEstoque venda = switch (origem) {
            case ESTORNO_VENDA -> OrigemMovimentoEstoque.VENDA;
            case ESTORNO_VENDA_ONLINE -> OrigemMovimentoEstoque.VENDA_ONLINE;
            default -> null;
        };
        if (venda != null && origemId != null) {
            Map<Long, BigDecimal> consumido = new TreeMap<>();
            jdbc.sql("select componente_id, sum(quantidade) q, sum(quantidade_pai) pai from montagem_baixa "
                    + "where origem_id = ? and origem_tipo in (?, ?) and produto_id = ? group by componente_id")
                    .params(origemId, venda.name(), origem.name(), produtoId)
                    .query(rs -> {
                        BigDecimal pai = rs.getBigDecimal("pai");
                        if (pai.signum() > 0) {
                            consumido.put(rs.getLong("componente_id"),
                                    rs.getBigDecimal("q").multiply(quantidade).divide(pai, 6, RoundingMode.HALF_UP));
                        }
                    });
            if (!consumido.isEmpty()) {
                return consumido;
            }
            // venda anterior à composição baixou o próprio produto: o estorno devolve o produto
            boolean baixouProduto = jdbc.sql("select count(*) from estoque_movimento "
                    + "where origem_tipo = ? and origem_id = ? and produto_id = ?")
                    .params(venda.name(), origemId, produtoId).query(Long.class).single() > 0;
            if (baixouProduto) {
                return Map.of();
            }
        }
        Map<Long, BigDecimal> total = new TreeMap<>();
        explodir(empresaId, produtoId, quantidade, total, 0);
        total.replaceAll((id, q) -> q.setScale(6, RoundingMode.HALF_UP));
        total.values().removeIf(q -> q.signum() == 0);
        return total;
    }

    private void explodir(Long empresaId, Long produtoId, BigDecimal quantidade, Map<Long, BigDecimal> total, int nivel) {
        Map<Long, BigDecimal> componentes = nivel < PROFUNDIDADE_MAXIMA ? componentes(empresaId, produtoId) : Map.of();
        if (componentes.isEmpty()) {
            if (nivel > 0) {
                total.merge(produtoId, quantidade, BigDecimal::add);
            }
            return;
        }
        componentes.forEach((id, porUnidade) -> explodir(empresaId, id, porUnidade.multiply(quantidade), total, nivel + 1));
    }

    private Map<Long, BigDecimal> componentes(Long empresaId, Long produtoId) {
        Date hoje = Date.valueOf(LocalDate.now());
        List<Integer> versao = jdbc.sql("select versao from composicao_venda where empresa_id = ? and produto_id = ? "
                + "and vigencia_inicio <= ? and (vigencia_fim is null or vigencia_fim >= ?) order by versao desc limit 1")
                .params(empresaId, produtoId, hoje, hoje).query(Integer.class).list();
        Map<Long, BigDecimal> componentes = new TreeMap<>();
        if (versao.isEmpty()) {
            kitRepository.findByProdutoKitId(produtoId)
                    .forEach(c -> componentes.merge(c.getProdutoComponenteId(), c.getQuantidade(), BigDecimal::add));
        } else {
            jdbc.sql("select componente_id, quantidade from composicao_venda "
                    + "where empresa_id = ? and produto_id = ? and versao = ?")
                    .params(empresaId, produtoId, versao.getFirst())
                    .query(rs -> {
                        componentes.merge(rs.getLong(1), rs.getBigDecimal(2), BigDecimal::add);
                    });
        }
        return componentes;
    }

    boolean jaBaixada(String chave) {
        return chave != null && jdbc.sql("select count(*) from montagem_baixa where chave = ?")
                .param(chave).query(Long.class).single() > 0;
    }

    void anotar(OrigemMovimentoEstoque origem, Long origemId, String chave, Long produtoId, BigDecimal quantidadePai,
            Long componenteId, BigDecimal quantidade) {
        jdbc.sql("insert into montagem_baixa (origem_tipo, origem_id, chave, produto_id, quantidade_pai, componente_id, "
                + "quantidade) values (?, ?, ?, ?, ?, ?, ?)")
                .params(origem.name(), origemId, chave, produtoId, quantidadePai, componenteId, quantidade).update();
    }
}
