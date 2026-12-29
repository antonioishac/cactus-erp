package br.com.cactuserp.pdv.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cactuserp.pdv.PdvApplication;
import br.com.cactuserp.pdv.repository.PdvOperadorRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** O login é único no PDV: a carga do ERP vincula o operador já existente em vez de criar um segundo. */
@EnabledIfEnvironmentVariable(named = "DB_PASSWORD", matches = ".+")
@SpringBootTest(classes = PdvApplication.class, properties = {
        "spring.datasource.username=root",
        "spring.datasource.password=${DB_PASSWORD}",
        "spring.datasource.hikari.maximum-pool-size=3"})
@Transactional
class ImportadorOperadorIT {

    @Autowired ImportadorCadastroErp importador;
    @Autowired PdvOperadorRepository operadores;
    @Autowired JdbcTemplate jdbc;

    @Test
    void cargaDoErpVinculaOperadorLocalERecriadoTomaOLogin() throws Exception {
        String login = "op" + System.nanoTime() % 1_000_000_000L;
        long erp = System.nanoTime() % 1_000_000_000L;
        jdbc.update("INSERT INTO COLABORADOR (NOME, NIVEL_AUTORIZACAO) VALUES (?, 'O')", login);
        jdbc.update("INSERT INTO PDV_OPERADOR (ID_COLABORADOR, LOGIN, SENHA) VALUES (LAST_INSERT_ID(), ?, 'x')", login);
        Long local = operadores.findByLogin(login).orElseThrow().getId();

        importar(erp, login);
        assertThat(operadores.findByLogin(login).orElseThrow().getId()).isEqualTo(local);

        importar(erp + 1, login); // usuário recriado no ERP com o mesmo login
        assertThat(operadores.findByLogin(login).orElseThrow().getId()).isNotEqualTo(local);
    }

    private void importar(long usuarioId, String login) throws Exception {
        importador.importarOperador(new ObjectMapper().readTree("{\"usuarioId\":" + usuarioId + ",\"login\":\"" + login
                + "\",\"nivelAutorizacao\":\"OPERADOR\",\"ativo\":true,\"senhaHash\":\"h\"}"));
    }
}
