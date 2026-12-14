package br.com.cactusdigital.erp.fiscal.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/** Garantia de banco: no máximo uma NF-e ativa por venda (canceladas/rejeitadas não contam). */
@Testcontainers
@SpringBootTest
class NotaFiscalUnicaPorVendaIntegrationTest {

    @Container
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0.22");

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @Autowired JdbcTemplate jdbc;
    @Autowired br.com.cactusdigital.erp.fiscal.service.NotaFiscalEletronicaService service;

    private long inserir(long vendaId, String situacao) {
        jdbc.update("""
                INSERT INTO nota_fiscal_eletronica
                    (venda_id, empresa_id, cliente_id, modelo, valor_total, situacao, data_criacao, data_atualizacao)
                VALUES (?, 1, 1, '55', 10, ?, NOW(6), NOW(6))
                """, vendaId, situacao);
        return jdbc.queryForObject("SELECT MAX(id) FROM nota_fiscal_eletronica", Long.class);
    }

    @Test
    void segundaNotaAtivaDaMesmaVendaViolaIndiceUnico() {
        inserir(100, "RASCUNHO");
        assertThatThrownBy(() -> inserir(100, "AUTORIZADA")).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void novaNotaPermitidaDepoisDeCancelarOuRejeitar() {
        long primeira = inserir(200, "RASCUNHO");
        jdbc.update("UPDATE nota_fiscal_eletronica SET situacao = 'CANCELADA' WHERE id = ?", primeira);
        inserir(200, "RASCUNHO");
        inserir(200, "REJEITADA");
        inserir(200, "CANCELADA");
        Integer total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM nota_fiscal_eletronica WHERE venda_id = 200", Integer.class);
        assertThat(total).isEqualTo(4);
    }

    @Test
    void listagemFiltraPorSituacaoEEmpresa() {
        long rejeitada = inserir(400, "REJEITADA");
        inserir(401, "RASCUNHO");
        var pagina = org.springframework.data.domain.PageRequest.of(0, 50);
        var situacao = br.com.cactusdigital.erp.fiscal.entity.SituacaoNotaFiscal.REJEITADA;

        assertThat(service.listar(situacao, 1L, pagina).getContent()).extracting(n -> n.id()).contains(rejeitada)
                .hasSizeLessThan((int) service.listar(null, null, pagina).getTotalElements());
        assertThat(service.listar(situacao, 99L, pagina).getTotalElements()).isZero();
    }

    @Test
    void vendasDiferentesNaoSeAfetam() {
        inserir(300, "RASCUNHO");
        inserir(301, "RASCUNHO");
    }
}
