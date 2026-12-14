package br.com.cactuserp.pdv.config;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Falha na subida, com mensagem clara, quando o banco não recebeu um script de {@code sql/}.
 * O PDV roda com {@code ddl-auto=none}: sem esta checagem a falta de tabela/coluna só aparece em runtime
 * (ex.: "Table 'cactus_pdv.pdv_tef_transacao' doesn't exist") no meio de uma venda.
 * Ao criar um script novo em {@code sql/}, acrescente aqui uma exigência (tabela ou coluna) que ele introduz.
 */
@Component
public class VerificadorSchema implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(VerificadorSchema.class);

    private record Exigencia(String script, String tabela, String coluna) {}

    private static final List<Exigencia> EXIGENCIAS = List.of(
            new Exigencia("sql/2026-12-13_tef_transacao.sql", "PDV_TEF_TRANSACAO", null),
            new Exigencia("sql/2026-12-13_tef_transacao.sql", "PDV_TOTAL_TIPO_PAGAMENTO", "ID_PDV_TEF_TRANSACAO"));

    private final JdbcTemplate jdbc;

    public VerificadorSchema(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void run(ApplicationArguments args) {
        List<String> pendentes = EXIGENCIAS.stream().filter(e -> !existe(e)).map(Exigencia::script).distinct().toList();
        if (!pendentes.isEmpty()) {
            throw new IllegalStateException("Banco desatualizado: aplique no schema do PDV os scripts " + pendentes
                    + " antes de subir o sistema.");
        }
        log.info("Schema do PDV conferido: nenhum script de sql/ pendente.");
    }

    private boolean existe(Exigencia e) {
        Integer n = e.coluna() == null
                ? jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = ?",
                        Integer.class, e.tabela())
                : jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = ? AND UPPER(COLUMN_NAME) = ?",
                        Integer.class, e.tabela(), e.coluna());
        return n != null && n > 0;
    }
}
