package br.com.cactusdigital.erp.fiscal.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.cactusdigital.erp.fiscal.entity.AmbienteFiscal;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalEletronica;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalEletronicaXml;
import br.com.cactusdigital.erp.fiscal.entity.SituacaoNotaFiscal;
import br.com.cactusdigital.erp.fiscal.repository.NotaFiscalEletronicaRepository;
import br.com.cactusdigital.erp.fiscal.repository.NotaFiscalEletronicaXmlRepository;
import java.io.ByteArrayInputStream;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

@Testcontainers
@SpringBootTest
class PacoteContadorIntegrationTest {

    @Container
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0.22");

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @Autowired WebApplicationContext contexto;
    @Autowired NotaFiscalEletronicaRepository notas;
    @Autowired NotaFiscalEletronicaXmlRepository xmls;
    MockMvc mvc;

    @BeforeEach
    void prepararMvc() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
    }

    private static RequestPostProcessor usuarioDaEmpresa1() {
        return jwt().jwt(j -> j.claim("usuarioId", 1L).claim("empresaId", 1L))
                .authorities(new SimpleGrantedAuthority("FISCAL_CONSULTAR"));
    }

    @Test
    void zipComXmlEIndiceSoDaPropriaEmpresa() throws Exception {
        criar(1L, 1L, "1".repeat(44));
        criar(2L, 1L, "2".repeat(44));

        byte[] zip = mvc.perform(get("/api/v1/contador/pacote").param("empresaId", "1")
                        .param("dataInicio", "2026-03-01").param("dataFim", "2026-03-31").with(usuarioDaEmpresa1()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        List<String> nomes = new ArrayList<>();
        try (var entrada = new ZipInputStream(new ByteArrayInputStream(zip))) {
            for (var e = entrada.getNextEntry(); e != null; e = entrada.getNextEntry()) {
                nomes.add(e.getName());
            }
        }
        assertThat(nomes).containsExactly("nfe/" + "1".repeat(44) + "-procNFe.xml", "indice.csv");

        mvc.perform(get("/api/v1/contador/pacote").param("empresaId", "2")
                        .param("dataInicio", "2026-03-01").param("dataFim", "2026-03-31").with(usuarioDaEmpresa1()))
                .andExpect(status().isForbidden());
    }

    private void criar(Long empresaId, Long numero, String chave) {
        var nota = notas.save(NotaFiscalEletronica.builder().empresaId(empresaId).vendaId(empresaId).clienteId(1L)
                .serie("1").numero(numero).chaveAcesso(chave).situacao(SituacaoNotaFiscal.AUTORIZADA)
                .dataEmissao(Instant.parse("2026-03-10T12:00:00Z")).ambiente(AmbienteFiscal.values()[0]).build());
        xmls.save(new NotaFiscalEletronicaXml(nota.getId(), "<nfeProc/>"));
    }
}
