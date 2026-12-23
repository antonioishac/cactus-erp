package br.com.cactuserp.pdv.service.autorizacao;

import br.com.cactuserp.pdv.PdvApplication;
import br.com.cactuserp.pdv.service.LoginService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Regressão (bug real da validação em janela): {@code LoginService} é {@code @Transactional(readOnly = true)} e a
 * auditoria gravava na mesma transação → "Connection is read-only", rastro perdido. Aqui SEM transação de teste
 * (commit real), no schema {@code cactus_pdv_e2e}; os dados criados são apagados ao final.
 */
@EnabledIfEnvironmentVariable(named = "DB_PASSWORD", matches = ".+")
@SpringBootTest(classes = PdvApplication.class, properties = {
        "spring.datasource.url=jdbc:mysql://localhost:3306/cactus_pdv_e2e",
        "spring.datasource.username=root",
        "spring.datasource.password=${DB_PASSWORD}",
        "spring.datasource.hikari.maximum-pool-size=3"})
class AutorizacaoAuditoriaSomenteLeituraIT {

    @Autowired JdbcTemplate jdbc;
    @Autowired LoginService loginService;
    @Autowired BCryptPasswordEncoder encoder;
    @Autowired CrachaHasher hasher;

    @Test
    void auditoriaGravaMesmoChamadaPeloLoginServiceSomenteLeitura() {
        String acao = "IT auditoria somente-leitura"; // sem dígitos: MascaraDados mascara números longos
        jdbc.update("DELETE FROM PDV_AUTORIZACAO_GERENCIAL WHERE ACAO = ?", acao);
        jdbc.update("INSERT INTO COLABORADOR (NOME, NIVEL_AUTORIZACAO) VALUES ('IT RO', 'G')");
        Long colaborador = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        jdbc.update("INSERT INTO PDV_OPERADOR (ID_COLABORADOR, LOGIN, SENHA, CRACHA_HASH) VALUES (?,?,?,?)",
                colaborador, "itro", encoder.encode("1234"), hasher.hash("IT-RO-CRACHA"));
        try {
            loginService.autorizarGerentePorCracha("IT-RO-CRACHA", "1234", acao);
            assertThatThrownBy(() -> loginService.autorizarGerentePorCracha("IT-RO-CRACHA", "errada", acao))
                    .hasMessage("Cartão ou senha inválidos.");
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM PDV_AUTORIZACAO_GERENCIAL WHERE ACAO = ? AND RESULTADO = 'A'",
                    Integer.class, acao)).isEqualTo(1);
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM PDV_AUTORIZACAO_GERENCIAL WHERE ACAO = ? AND RESULTADO = 'N'",
                    Integer.class, acao)).isEqualTo(1);
        } finally {
            jdbc.update("DELETE FROM PDV_AUTORIZACAO_GERENCIAL WHERE ACAO = ?", acao);
            jdbc.update("DELETE FROM PDV_OPERADOR WHERE LOGIN = 'itro'");
            jdbc.update("DELETE FROM COLABORADOR WHERE ID = ?", colaborador);
        }
    }
}
