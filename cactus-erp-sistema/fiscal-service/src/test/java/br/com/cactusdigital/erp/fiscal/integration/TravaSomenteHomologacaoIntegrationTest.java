package br.com.cactusdigital.erp.fiscal.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.fiscal.client.CadastroClient;
import br.com.cactusdigital.erp.fiscal.client.VendaClient;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaConfiguracaoFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaFiscalDTO;
import br.com.cactusdigital.erp.fiscal.dto.CancelarNotaFiscalRequest;
import br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode;
import br.com.cactusdigital.erp.fiscal.sefaz.EmissorNfe;
import br.com.cactusdigital.erp.fiscal.sefaz.EventosNfe;
import br.com.cactusdigital.erp.fiscal.sefaz.FiscalProperties;
import br.com.cactusdigital.erp.fiscal.service.NotaFiscalEletronicaService;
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

/**
 * A3-02 / HML-SEG-01 com o contexto Spring real (binding de {@code cactus.fiscal.certificados.*}, serviços e banco):
 * um alias A3 recusa emissão e cancelamento em produção com 422 {@code FISCAL_CERTIFICADO_SOMENTE_HOMOLOGACAO}, sem
 * chamar a SEFAZ nem abrir o token. Nenhum certificado real, PIN ou rede é usado — os clientes SEFAZ são mocks.
 */
@Testcontainers
@SpringBootTest
class TravaSomenteHomologacaoIntegrationTest {

    @Container
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0.22");

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("cactus.fiscal.certificados.a3teste.tipo", () -> "WINDOWS_MY");
        registry.add("cactus.fiscal.certificados.a3teste.cn", () -> "EMPRESA FICTICIA");
    }

    private static final java.util.concurrent.atomic.AtomicLong VENDA = new java.util.concurrent.atomic.AtomicLong(7000);

    @MockitoBean CadastroClient cadastroClient;
    @MockitoBean VendaClient vendaClient;
    @MockitoBean EmissorNfe emissorNfe;
    @MockitoBean EventosNfe eventosNfe;

    @Autowired JdbcTemplate jdbc;
    @Autowired NotaFiscalEletronicaService service;
    @Autowired br.com.cactusdigital.erp.fiscal.service.MdfeCabecalhoService mdfeService;
    @Autowired br.com.cactusdigital.erp.fiscal.service.CteCabecalhoService cteService;
    @Autowired FiscalProperties properties;

    @Test
    void aliasA3NasPropriedadesNasceTravadoPorPadrao() {
        var entrada = properties.certificados().get("a3teste");

        assertThat(entrada.tipoEfetivo().isA3()).isTrue();
        assertThat(entrada.somenteHomologacaoEfetivo()).isTrue();
        assertThat(entrada.senha()).as("A3 nunca tem senha/PIN em configuração").isNull();
    }

    @Test
    void emissaoEmProducaoComAliasA3EhRecusadaSemChamarASefaz() {
        long id = inserirNota("RASCUNHO", "PRODUCAO");
        prepararCadastro();

        assertThatThrownBy(() -> service.emitir(id)).isInstanceOfSatisfying(BusinessException.class, e -> {
            assertThat(e.getErrorCode()).isEqualTo(FiscalErrorCode.CERTIFICADO_SOMENTE_HOMOLOGACAO);
            assertThat(e.getErrorCode().codigo()).isEqualTo("FISCAL_CERTIFICADO_SOMENTE_HOMOLOGACAO");
        });
        verify(emissorNfe, never()).autorizar(any(), any(), any(), any(), any(), any());
    }

    @Test
    void cancelamentoEmProducaoComAliasA3EhRecusadoSemChamarASefaz() {
        long id = inserirNota("AUTORIZADA", "PRODUCAO");
        prepararCadastro();

        assertThatThrownBy(() -> service.cancelar(id, new CancelarNotaFiscalRequest("justificativa com mais de quinze caracteres")))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(FiscalErrorCode.CERTIFICADO_SOMENTE_HOMOLOGACAO));
        verify(eventosNfe, never()).cancelar(any(), any(), any(), any());
    }

    /** A3-06: o MDF-e direto na SEFAZ (provedor padrão) passa pela mesma trava, antes de abrir token ou rede. */
    @Test
    void mdfeEmitirEEncerrarEmProducaoComAliasA3SaoRecusados() {
        prepararCadastro();
        long rascunho = inserirMdfe("RASCUNHO");
        long autorizada = inserirMdfe("AUTORIZADA");

        for (Runnable acao : java.util.List.<Runnable>of(
                () -> mdfeService.emitir(rascunho),
                () -> mdfeService.encerrar(autorizada, new br.com.cactusdigital.erp.fiscal.dto.EncerrarMdfeRequest(null, 3550308)),
                () -> mdfeService.cancelar(autorizada, new br.com.cactusdigital.erp.fiscal.dto.CancelarMdfeRequest("justificativa com mais de quinze caracteres")))) {
            assertThatThrownBy(acao::run).isInstanceOfSatisfying(BusinessException.class,
                    e -> assertThat(e.getErrorCode()).isEqualTo(FiscalErrorCode.CERTIFICADO_SOMENTE_HOMOLOGACAO));
        }
    }

    /** A3-06: o CT-e direto na SEFAZ (provedor padrão) passa pela mesma trava, antes de abrir token ou rede. */
    @Test
    void cteEmitirEmProducaoComAliasA3EhRecusado() {
        prepararCadastro();
        jdbc.update("""
                INSERT INTO cte_cabecalho (venda_id, empresa_id, cliente_id, transportadora_id, tomador, situacao, ambiente, data_criacao, data_atualizacao)
                VALUES (?, 1, 1, 1, 'REMETENTE', 'RASCUNHO', 'PRODUCAO', NOW(6), NOW(6))""", System.nanoTime());
        long id = jdbc.queryForObject("SELECT MAX(id) FROM cte_cabecalho", Long.class);

        assertThatThrownBy(() -> cteService.emitir(id)).isInstanceOfSatisfying(BusinessException.class,
                e -> assertThat(e.getErrorCode()).isEqualTo(FiscalErrorCode.CERTIFICADO_SOMENTE_HOMOLOGACAO));
    }

    private long inserirMdfe(String situacao) {
        jdbc.update("""
                INSERT INTO mdfe_cabecalho (empresa_id, uf, situacao, ambiente, data_emissao, data_criacao, data_atualizacao)
                VALUES (1, 'SP', ?, 'PRODUCAO', NOW(6), NOW(6), NOW(6))""", situacao);
        return jdbc.queryForObject("SELECT MAX(id) FROM mdfe_cabecalho", Long.class);
    }

    private void prepararCadastro() {
        when(cadastroClient.buscarEmpresa(any())).thenReturn(mock(EmpresaFiscalDTO.class));
        when(cadastroClient.buscarConfiguracaoFiscal(any())).thenReturn(
                new EmpresaConfiguracaoFiscalDTO(1L, "A3", "a3teste", "PRODUCAO", "1", 1L, "1", 1L, "1", 1L, "1", 1L, "1", 1L));
        when(vendaClient.buscarVenda(any())).thenReturn(mock(br.com.cactusdigital.erp.fiscal.client.dto.VendaClienteDTO.class));
        when(cadastroClient.buscarFormaPagamento(any())).thenReturn(mock(br.com.cactusdigital.erp.fiscal.client.dto.FormaPagamentoFiscalDTO.class));
    }

    private long inserirNota(String situacao, String ambiente) {
        jdbc.update("""
                INSERT INTO nota_fiscal_eletronica
                    (venda_id, empresa_id, cliente_id, modelo, valor_total, situacao, ambiente, data_criacao, data_atualizacao)
                VALUES (?, 1, 1, '55', 10, ?, ?, NOW(6), NOW(6))
                """, VENDA.incrementAndGet(), situacao, ambiente);
        return jdbc.queryForObject("SELECT MAX(id) FROM nota_fiscal_eletronica", Long.class);
    }
}
