package br.com.cactuserp.pdv.service.autorizacao;

import br.com.cactuserp.pdv.PdvApplication;
import br.com.cactuserp.pdv.entity.PdvOperador;
import br.com.cactuserp.pdv.repository.PdvOperadorRepository;
import br.com.cactuserp.pdv.service.LoginService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Integração real (MySQL, schema de teste {@code cactus_pdv_e2e} — nunca o real), tudo em transação revertida:
 * coluna {@code CRACHA_HASH}, unicidade, autorização por cartão + senha e gravação em {@code PDV_AUTORIZACAO_GERENCIAL}.
 */
@EnabledIfEnvironmentVariable(named = "DB_PASSWORD", matches = ".+")
@SpringBootTest(classes = PdvApplication.class, properties = {
        "spring.datasource.url=jdbc:mysql://localhost:3306/cactus_pdv_e2e",
        "spring.datasource.username=root",
        "spring.datasource.password=${DB_PASSWORD}",
        "spring.datasource.hikari.maximum-pool-size=3"})
@Transactional
class AutorizacaoGerencialIT {

    @Autowired JdbcTemplate jdbc;
    @Autowired PdvOperadorRepository repo;
    @Autowired AutorizacaoGerencialService service;
    @Autowired LoginService loginService;
    @Autowired BCryptPasswordEncoder encoder;
    @Autowired CrachaHasher hasher;

    private long gerenteId;
    private long operadorId;

    @BeforeEach
    void preparar() {
        gerenteId = criar("itger", "1234", "G");
        operadorId = criar("itop", "9999", "O");
    }

    @Test
    void vinculaCrachaGravaSoHashEAutorizaComSenha() {
        service.vincularCracha(gerenteId, "IT-CRACHA-1", "1234");
        repo.flush();
        String gravado = jdbc.queryForObject("SELECT CRACHA_HASH FROM PDV_OPERADOR WHERE ID = ?", String.class, gerenteId);
        assertThat(gravado).isEqualTo(hasher.hash("IT-CRACHA-1")).doesNotContain("IT-CRACHA-1");

        PdvOperador autorizador = loginService.autorizarGerentePorCracha("IT-CRACHA-1", "1234", "Cancelar cupom IT");
        assertThat(autorizador.getId()).isEqualTo(gerenteId);
        assertThatThrownBy(() -> loginService.autorizarGerentePorCracha("IT-CRACHA-1", "errada", "Cancelar cupom IT"))
                .hasMessage("Cartão ou senha inválidos.");

        // A gravação da auditoria (REQUIRES_NEW, commit próprio) é verificada em AutorizacaoAuditoriaSomenteLeituraIT.
    }

    @Test
    void crachaUnicoEOperadorComumNaoRecebeCracha() {
        service.vincularCracha(gerenteId, "IT-CRACHA-2", "1234");
        assertThatThrownBy(() -> service.vincularCracha(operadorId, "IT-CRACHA-2", "9999"))
                .hasMessageContaining("Só Gerente ou Supervisor");
        long outroGerente = criar("itger2", "4321", "S");
        assertThatThrownBy(() -> service.vincularCracha(outroGerente, "IT-CRACHA-2", "4321"))
                .hasMessageContaining("já está vinculado");
        service.removerCracha(gerenteId);
        assertThatThrownBy(() -> service.autorizarPorCracha("IT-CRACHA-2", "1234", "x")).hasMessage("Cartão ou senha inválidos.");
    }

    private long criar(String login, String senha, String nivel) {
        jdbc.update("INSERT INTO COLABORADOR (NOME, NIVEL_AUTORIZACAO) VALUES (?, ?)", login, nivel);
        Long colaborador = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        jdbc.update("INSERT INTO PDV_OPERADOR (ID_COLABORADOR, LOGIN, SENHA) VALUES (?,?,?)", colaborador, login, encoder.encode(senha));
        return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }
}
