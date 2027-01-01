package br.com.cactuserp.pdv.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assumptions.assumeThat;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

/**
 * As migrations do Flyway contra um MySQL real, nos dois caminhos que existem em campo:
 * banco novo (V1 + V2 + V3) e banco antigo (schema-base + scripts de {@code sql/} já aplicados à mão, marcado como
 * V1 pelo baseline). Os dois têm de acabar com exatamente o mesmo schema.
 *
 * <p>Só roda com {@code DB_PASSWORD} (root do MySQL local) e SEMPRE no schema de teste {@code cactus_pdv_e2e},
 * que é apagado e recriado a cada execução. Recusa qualquer outro nome de schema. Fora do {@code mvn test} padrão (sufixo IT).
 */
class FlywayMigracaoIT {

    private static final String SCHEMA = "cactus_pdv_e2e";
    private static final String URL_SERVIDOR = "jdbc:mysql://localhost:3306/?allowMultiQueries=true";
    private static final String URL = "jdbc:mysql://localhost:3306/" + SCHEMA + "?allowMultiQueries=true";

    private static String senha() {
        return System.getenv("DB_PASSWORD");
    }

    private static void recriarSchema() throws Exception {
        assertThat(SCHEMA).endsWith("_e2e"); // nunca o schema real do PDV
        try (Connection c = DriverManager.getConnection(URL_SERVIDOR, "root", senha()); var st = c.createStatement()) {
            st.execute("DROP DATABASE IF EXISTS " + SCHEMA);
            st.execute("CREATE DATABASE " + SCHEMA + " CHARACTER SET utf8mb4");
        }
    }

    private static Flyway flyway(boolean baseline) {
        return Flyway.configure()
                .dataSource(URL, "root", senha())
                .locations("classpath:db/migration")
                .baselineOnMigrate(baseline)
                .baselineVersion("1")
                .load();
    }

    private static List<String> assinatura() throws Exception {
        List<String> linhas = new ArrayList<>();
        try (Connection c = DriverManager.getConnection(URL, "root", senha()); var st = c.createStatement()) {
            consultar(st, linhas, "COL", "SELECT CONCAT_WS('|', TABLE_NAME, COLUMN_NAME, COLUMN_TYPE, IS_NULLABLE, IFNULL(COLUMN_DEFAULT,'~'), EXTRA)"
                    + " FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = '" + SCHEMA + "' AND TABLE_NAME <> 'flyway_schema_history'");
            consultar(st, linhas, "IDX", "SELECT CONCAT_WS('|', TABLE_NAME, INDEX_NAME, NON_UNIQUE, GROUP_CONCAT(COLUMN_NAME ORDER BY SEQ_IN_INDEX))"
                    + " FROM information_schema.STATISTICS WHERE TABLE_SCHEMA = '" + SCHEMA + "' AND TABLE_NAME <> 'flyway_schema_history'"
                    + " GROUP BY TABLE_NAME, INDEX_NAME, NON_UNIQUE");
            consultar(st, linhas, "FK", "SELECT CONCAT_WS('|', TABLE_NAME, CONSTRAINT_NAME, REFERENCED_TABLE_NAME, COLUMN_NAME, REFERENCED_COLUMN_NAME)"
                    + " FROM information_schema.KEY_COLUMN_USAGE WHERE TABLE_SCHEMA = '" + SCHEMA + "' AND REFERENCED_TABLE_NAME IS NOT NULL");
        }
        linhas.sort(String::compareTo);
        return linhas;
    }

    private static void consultar(java.sql.Statement st, List<String> destino, String tipo, String sql) throws Exception {
        try (ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                destino.add(tipo + "|" + rs.getString(1));
            }
        }
    }

    private static void executar(Path script) throws Exception {
        try (Connection c = DriverManager.getConnection(URL, "root", senha())) {
            ScriptUtils.executeSqlScript(c, new FileSystemResource(script));
        }
    }

    /** O ERP deduplica por dispositivo + id local: banco novo precisa de nome novo; banco que já enviou mantém o seu. */
    @Test
    void cadaBancoNovoGanhaSufixoProprioEBancoQueJaEnviouNao() throws Exception {
        assumeThat(senha()).as("DB_PASSWORD (root do MySQL local) para o schema " + SCHEMA).isNotBlank();

        String primeiro = sufixoDeBancoRecriado();
        assertThat(primeiro).matches("[0-9a-f]{6}");
        assertThat(sufixoDeBancoRecriado()).matches("[0-9a-f]{6}").isNotEqualTo(primeiro);

        recriarSchema();
        Flyway.configure().dataSource(URL, "root", senha()).locations("classpath:db/migration").target("26").load().migrate();
        try (Connection c = DriverManager.getConnection(URL, "root", senha()); var st = c.createStatement()) {
            st.execute("INSERT INTO SINCRONIZACAO_ENVIO (TIPO_REGISTRO, ID_LOCAL, ID_ORIGEM, STATUS, TENTATIVAS, DATA_CRIACAO) "
                    + "VALUES ('SANGRIA', 1, 'CAIXA01:SA:1', 'E', 1, NOW())");
        }
        flyway(false).migrate();
        assertThat(sufixo()).isEmpty();
    }

    private static String sufixoDeBancoRecriado() throws Exception {
        recriarSchema();
        flyway(false).migrate();
        return sufixo();
    }

    private static String sufixo() throws Exception {
        try (Connection c = DriverManager.getConnection(URL, "root", senha()); var st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT SUFIXO FROM SINCRONIZACAO_INSTALACAO WHERE ID = 1")) {
            rs.next();
            return rs.getString(1);
        }
    }

    @Test
    void bancoNovoEBancoAntigoComScriptsManuaisTerminamIguais() throws Exception {
        assumeThat(senha()).as("DB_PASSWORD (root do MySQL local) para o schema " + SCHEMA).isNotBlank();

        // 1) banco novo: V1, V2 e V3
        recriarSchema();
        var novo = flyway(false).migrate();
        assertThat(novo.success).isTrue();
        int total = new org.springframework.core.io.support.PathMatchingResourcePatternResolver()
                .getResources("classpath:db/migration/V*.sql").length;
        assertThat(novo.migrationsExecuted).as("todas as migrations V*.sql do projeto").isEqualTo(total);
        List<String> schemaNovo = assinatura();
        assertThat(schemaNovo).anyMatch(l -> l.startsWith("COL|PDV_TEF_TRANSACAO|"))
                .anyMatch(l -> l.startsWith("COL|PDV_NFCE_XML|"))
                .anyMatch(l -> l.startsWith("COL|SINCRONIZACAO_ENVIO|"))
                .noneMatch(l -> l.contains("ACBR_MONITOR_ENDERECO"));

        // 2) banco antigo: schema-base + scripts de sql/ aplicados à mão (como em campo), depois o Flyway com baseline
        recriarSchema();
        executar(Path.of("src/main/resources/db/migration/V1__schema_base.sql"));
        executar(Path.of("src/test/resources/legacy-sql/2026-11-01_nfce_emissao_direta.sql"));
        executar(Path.of("src/test/resources/legacy-sql/2026-12-13_tef_transacao.sql"));
        var antigo = flyway(true).migrate();
        assertThat(antigo.success).isTrue();
        assertThat(antigo.migrationsExecuted).isEqualTo(total - 1); // V1 só marcada; as demais rodam e nada mudam
        assertThat(assinatura()).isEqualTo(schemaNovo);

        // 3) rodar de novo não faz nada
        assertThat(flyway(true).migrate().migrationsExecuted).isZero();

        // 4) banco que só tinha o schema-base (sem os scripts): o Flyway completa
        recriarSchema();
        executar(Path.of("src/main/resources/db/migration/V1__schema_base.sql"));
        assertThat(flyway(true).migrate().migrationsExecuted).isEqualTo(total - 1);
        assertThat(assinatura()).isEqualTo(schemaNovo);
    }
}
