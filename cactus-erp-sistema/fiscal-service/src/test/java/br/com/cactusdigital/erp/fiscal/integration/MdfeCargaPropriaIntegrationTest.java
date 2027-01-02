package br.com.cactusdigital.erp.fiscal.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.fiscal.client.CadastroClient;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaConfiguracaoFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaFiscalDTO;
import br.com.cactusdigital.erp.fiscal.dto.CancelarNotaFiscalRequest;
import br.com.cactusdigital.erp.fiscal.dto.GerarMdfeCargaPropriaRequest;
import br.com.cactusdigital.erp.fiscal.dto.MdfeCabecalhoResponse;
import br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode;
import br.com.cactusdigital.erp.fiscal.service.MdfeCabecalhoService;
import br.com.cactusdigital.erp.fiscal.service.MdfeCargaPropriaService;
import br.com.cactusdigital.erp.fiscal.service.NotaFiscalEletronicaService;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/** MDF-e de carga própria com banco real: migration V30, destino lido do nfeProc, vínculo e bloqueios da NF-e. */
@Testcontainers
@SpringBootTest
class MdfeCargaPropriaIntegrationTest {

    @Container
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0.22");

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @MockitoBean CadastroClient cadastroClient;

    @Autowired JdbcTemplate jdbc;
    @Autowired MdfeCargaPropriaService service;
    @Autowired MdfeCabecalhoService mdfeService;
    @Autowired NotaFiscalEletronicaService notaService;

    @Test
    void geraComDadosDaNfeBloqueiaRepeticaoECancelamentoELiberaAoExcluir() {
        prepararCadastro();
        long nota = inserirNota("12.500", "0001");
        assertThat(service.listarNfesDisponiveis(1L)).extracting(n -> n.id()).contains(nota);

        MdfeCabecalhoResponse mdfe = service.gerar(request(nota));

        assertThat(mdfe.tipoEmitente()).isEqualTo("2");
        assertThat(mdfe.valorTotalCarga()).isEqualByComparingTo("150.00");
        assertThat(mdfe.pesoBrutoTotal()).isEqualByComparingTo("12.5");
        assertThat(mdfe.documentos()).singleElement().satisfies(d -> {
            assertThat(d.notaFiscalId()).isEqualTo(nota);
            assertThat(d.cteCabecalhoId()).isNull();
            assertThat(d.municipioDescargaCodigoIbge()).isEqualTo(3509502);
            assertThat(d.municipioDescargaNome()).isEqualTo("Campinas");
        });
        assertThat(mdfeService.buscarPorId(mdfe.id()).documentos()).hasSize(1);
        assertThat(service.listarNfesDisponiveis(1L)).extracting(n -> n.id()).doesNotContain(nota);
        assertThatThrownBy(() -> service.gerar(request(nota))).isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> notaService.cancelar(nota, new CancelarNotaFiscalRequest("justificativa com mais de quinze caracteres")))
                .isInstanceOfSatisfying(ConflictException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(FiscalErrorCode.NFE_VINCULADA_A_MDFE));

        mdfeService.excluir(mdfe.id());
        assertThat(service.listarNfesDisponiveis(1L)).extracting(n -> n.id()).contains(nota);
    }

    @Test
    void semPesoNaNfeExigePesoInformado() {
        prepararCadastro();
        long nota = inserirNota(null, "0002");

        assertThatThrownBy(() -> service.gerar(request(nota))).isInstanceOfSatisfying(BusinessException.class,
                e -> assertThat(e.getErrorCode()).isEqualTo(FiscalErrorCode.MDFE_DADOS_OBRIGATORIOS));
    }

    private static GerarMdfeCargaPropriaRequest request(long nota) {
        return new GerarMdfeCargaPropriaRequest(1L, List.of(nota), "ABC1D23", null, null, new BigDecimal("2000"), null,
                null, null, "JOAO DA SILVA", "52998224725", null, null, null, null);
    }

    private void prepararCadastro() {
        when(cadastroClient.buscarEmpresa(1L)).thenReturn(new EmpresaFiscalDTO(1L, "EMPRESA DE TESTE LTDA", "TESTE",
                "11222333000181", "110042490114", "1", null, "Rua Teste", "100", null, "Centro", "01000-000", "Sao Paulo", "SP",
                3550308, 35));
        var configuracao = new EmpresaConfiguracaoFiscalDTO(1L, "A1", "teste", "HOMOLOGACAO",
                "1", 1L, "1", 1L, "1", 1L, "1", 1L, "1", 1L);
        when(cadastroClient.buscarConfiguracaoFiscal(1L)).thenReturn(configuracao);
        when(cadastroClient.reservarProximoNumeroMdfe(1L)).thenReturn(configuracao);
    }

    private long inserirNota(String pesoXml, String sufixo) {
        jdbc.update("""
                INSERT INTO nota_fiscal_eletronica (empresa_id, modelo, serie, numero, chave_acesso, situacao, ambiente, valor_total,
                    data_criacao, data_atualizacao)
                VALUES (1, '55', '1', ?, ?, 'AUTORIZADA', 'HOMOLOGACAO', 150, NOW(6), NOW(6))
                """, Integer.parseInt(sufixo), "3526101122233300018155001000000001100000" + sufixo);
        long id = jdbc.queryForObject("SELECT MAX(id) FROM nota_fiscal_eletronica", Long.class);
        jdbc.update("""
                INSERT INTO nota_fiscal_eletronica_item (nota_fiscal_id, numero_item, produto_id, descricao, ncm, quantidade,
                    valor_unitario, valor_total, data_criacao, data_atualizacao)
                VALUES (?, 1, 1, 'Autopecas', '87089990', 1, 150, 150, NOW(6), NOW(6))
                """, id);
        String volumes = pesoXml == null ? "" : "<transp><vol><pesoB>" + pesoXml + "</pesoB></vol></transp>";
        jdbc.update("INSERT INTO nota_fiscal_eletronica_xml (nota_fiscal_id, xml_processado, data_criacao) VALUES (?, ?, NOW(6))", id,
                "<nfeProc xmlns=\"http://www.portalfiscal.inf.br/nfe\"><NFe><infNFe><dest><enderDest><cMun>3509502</cMun>"
                        + "<xMun>Campinas</xMun><UF>SP</UF><CEP>13000000</CEP></enderDest></dest>" + volumes
                        + "</infNFe></NFe></nfeProc>");
        return id;
    }
}
