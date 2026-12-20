package br.com.cactuserp.pdv.perf;

import br.com.cactuserp.pdv.PdvApplication;
import br.com.cactuserp.pdv.service.ProdutoService;
import br.com.cactuserp.pdv.service.dto.PesquisarProdutoDTO;
import jakarta.persistence.EntityManagerFactory;
import java.util.List;
import java.util.function.Supplier;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Benchmark MANUAL da tela de pesquisa de produto (F11) contra o schema de teste {@code cactus_pdv_e2e}
 * com massa sintética (produtos {@code CODIGO_INTERNO LIKE 'PERF-%'}). Só imprime números; não faz asserção.
 * Habilitar com {@code PDV_PERF=1} além do {@code DB_PASSWORD}.
 */
@EnabledIfEnvironmentVariable(named = "PDV_PERF", matches = "1")
@EnabledIfEnvironmentVariable(named = "DB_PASSWORD", matches = ".+")
@SpringBootTest(classes = PdvApplication.class, properties = {
        "spring.datasource.url=jdbc:mysql://localhost:3306/cactus_pdv_e2e",
        "spring.datasource.username=root",
        "spring.datasource.password=${DB_PASSWORD}",
        "spring.datasource.hikari.maximum-pool-size=1"})
class PesquisaProdutoPerfIT {

    @Autowired ProdutoService service;
    @Autowired EntityManagerFactory emf;
    @Autowired JdbcTemplate jdbc;
    @Autowired br.com.cactuserp.pdv.repository.ProdutoRepository produtoRepo;
    @Autowired br.com.cactuserp.pdv.repository.ProdutoUnidadeRepository unidadeRepo;

    /** Replica do algoritmo ANTIGO (findAll + findById da unidade por linha), limitada a N linhas mapeadas. */
    private void baselineLegado(int n) {
        var stats = emf.unwrap(SessionFactory.class).getStatistics();
        stats.clear();
        long t0 = System.nanoTime();
        var todos = produtoRepo.findAll();
        long tLoad = (System.nanoTime() - t0) / 1_000_000;
        long loadQueries = stats.getPrepareStatementCount();
        long t1 = System.nanoTime();
        int mapeados = 0;
        for (var p : todos) {
            if (mapeados++ >= n) break;
            if (p.getProdutoUnidade() != null) unidadeRepo.findById(p.getProdutoUnidade()).orElse(null);
        }
        long tMap = (System.nanoTime() - t1) / 1_000_000;
        Runtime rt = Runtime.getRuntime();
        System.out.printf("PERF-LEGADO | findAll de %d entidades: %d ms (%d queries) | mapear %d linhas com findById(unidade) por linha: %d ms (%d queries) | heapMB=%d%n",
                todos.size(), tLoad, loadQueries, n, tMap, stats.getPrepareStatementCount() - loadQueries,
                (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024));
    }

    /** Pool de 1 conexão: Com_select da sessão = SELECTs do app (menos o SHOW, que não conta). */
    private long selects() {
        return Long.parseLong(jdbc.queryForMap("SHOW SESSION STATUS LIKE 'Com_select'").get("Value").toString());
    }

    private <T> void medir(String rotulo, Supplier<T> acao) {
        for (int i = 0; i < 2; i++) acao.get(); // aquece
        long q0 = selects();
        long t0 = System.nanoTime();
        T r = acao.get();
        long ms = (System.nanoTime() - t0) / 1_000_000;
        int n = r instanceof List<?> l ? l.size() : 1;
        Runtime rt = Runtime.getRuntime();
        System.out.printf("PERF | %-42s | %6d ms | linhas=%-7d | queries=%-7d | heapUsadoMB=%d%n", rotulo, ms, n,
                selects() - q0, (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024));
    }

    @Test
    void medir() {
        baselineLegado(2000);
        if (System.getenv("PERF_SO_LEGADO") != null) return;
        System.out.println("PERF | produtos no schema = " + jdbc.queryForObject("SELECT COUNT(*) FROM PRODUTO", Long.class));
        medir("abrir tela (filtro vazio)", () -> service.paraPesquisa(null));
        medir("digitar 'arroz'", () -> service.paraPesquisa("arroz"));
        medir("digitar 'arroz premium 1'", () -> service.paraPesquisa("arroz premium 1"));
        medir("digitar 'zzzz' (sem resultado)", () -> service.paraPesquisa("zzzz"));
        medir("digitar GTIN 7890000012345", () -> service.paraPesquisa("7890000012345"));
        medir("caixa: buscarPorCodigo(gtin)", () -> service.buscarPorCodigo("7890000012345"));
        medir("caixa: buscarPorCodigoBalanca", () -> service.buscarPorCodigoBalanca(110010));
    }
}
