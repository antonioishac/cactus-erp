package br.com.cactusdigital.erp.fiscal.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.fiscal.client.CadastroClient;
import br.com.cactusdigital.erp.fiscal.client.LojaVirtualClient;
import br.com.cactusdigital.erp.fiscal.client.dto.AliquotaIbsCbsDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.ClassificacaoIbsCbsDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaConfiguracaoFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.ItemPedidoLojaClienteDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.LojaClienteDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.PedidoLojaClienteDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.ProdutoFiscalDTO;
import br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode;
import br.com.cactusdigital.erp.fiscal.service.NotaFiscalConsumidorService;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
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
 * Composição da NFC-e da Loja no Regime Normal (CRT 3) com contexto Spring e MySQL reais (Testcontainers): tributação
 * por item lida do cadastro do produto (cliente mock), IBS/CBS calculado e persistido, aviso (nunca bloqueio) sem
 * classificação, recusa sem alíquota oficial (2027+) e CST fora do conjunto suportado — recusas sem queimar numeração.
 * Nada é emitido: nenhum ACBr, nenhum certificado.
 */
@Testcontainers
@SpringBootTest
class NfceRegimeNormalIntegrationTest {

    @Container
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0.22");

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry registry) {
        registry.add("cactus.fiscal.fim-pis-cofins", () -> "2099-01-01"); // compõe com "hoje" e asserta PIS/Cofins
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @MockitoBean CadastroClient cadastroClient;
    @MockitoBean LojaVirtualClient lojaVirtualClient;

    @Autowired NotaFiscalConsumidorService service;
    @Autowired JdbcTemplate jdbc;

    private static long pedidoSeq = 70_000;
    private long pedidoId;

    @BeforeEach
    void preparar() {
        reset(cadastroClient, lojaVirtualClient);
        pedidoId = ++pedidoSeq;
        when(lojaVirtualClient.buscarLoja(anyLong())).thenReturn(new LojaClienteDTO(1L, "Loja", 10L, "loja"));
        when(cadastroClient.reservarProximoNumeroNfce(anyLong())).thenReturn(
                new EmpresaConfiguracaoFiscalDTO(10L, null, null, "HOMOLOGACAO", "1", 1L, "1", 1L, "1", 55L, "1", 1L, "1", 1L));
        when(cadastroClient.buscarClassificacaoIbsCbs("000001"))
                .thenReturn(new ClassificacaoIbsCbsDTO("000001", "000", true, false, null, null, null));
        when(cadastroClient.buscarAliquotasIbsCbs(any()))
                .thenReturn(new AliquotaIbsCbsDTO(2026, new BigDecimal("0.1"), BigDecimal.ZERO, new BigDecimal("0.9")));
    }

    private void empresa(String crt) {
        EmpresaFiscalDTO empresa = mock(EmpresaFiscalDTO.class);
        when(empresa.crt()).thenReturn(crt);
        when(cadastroClient.buscarEmpresa(10L)).thenReturn(empresa);
    }

    private static ProdutoFiscalDTO produto(Long id, String cstIcms, String classificacao, String cstIbsCbs) {
        return new ProdutoFiscalDTO(id, null, "P" + id, "Camiseta", null, "61091000", "UN", cstIcms, null,
                new BigDecimal("18"), null, new BigDecimal("1.65"), new BigDecimal("7.6"), cstIbsCbs, classificacao);
    }

    private void pedido(Long produtoErpId) {
        ItemPedidoLojaClienteDTO item = new ItemPedidoLojaClienteDTO(1L, 5L, "SKU", "Camiseta", "61091000", null, produtoErpId,
                BigDecimal.ONE, new BigDecimal("100.00"), new BigDecimal("100.00"));
        when(lojaVirtualClient.buscarPedido(pedidoId)).thenReturn(new PedidoLojaClienteDTO(pedidoId, 1L, 1L, "Carla", null, null,
                null, null, null, null, null, null, null, "PIX", null, null, new BigDecimal("100.00"), "PAGO", List.of(item)));
    }

    private Map<String, Object> itemPersistido() {
        return jdbc.queryForMap("""
                SELECT i.* FROM nota_fiscal_consumidor_item i
                JOIN nota_fiscal_consumidor n ON n.id = i.nota_fiscal_consumidor_id WHERE n.pedido_id = ?""", pedidoId);
    }

    @Test
    void comPosicionamentoCompletoGravaIcmsPisCofinsEIbsCbsDoCadastro() {
        empresa("3");
        pedido(7L);
        when(cadastroClient.buscarProduto(7L)).thenReturn(produto(7L, "CST_00", "000001", "000"));

        service.gerarDePedido(pedidoId);

        Map<String, Object> item = itemPersistido();
        assertThat(item.get("produto_erp_id")).isEqualTo(7L);
        assertThat(item.get("csosn")).isNull();
        assertThat(item.get("cst_icms")).isEqualTo("00");
        assertThat((BigDecimal) item.get("aliquota_icms")).isEqualByComparingTo("18");
        assertThat((BigDecimal) item.get("valor_icms")).isEqualByComparingTo("18.00");
        assertThat(item.get("cst_pis")).isEqualTo("01");
        assertThat((BigDecimal) item.get("valor_pis")).isEqualByComparingTo("1.65");
        assertThat(item.get("cst_cofins")).isEqualTo("01");
        assertThat((BigDecimal) item.get("valor_cofins")).isEqualByComparingTo("7.60");
        assertThat(item.get("cst_ibs_cbs")).isEqualTo("000");
        assertThat(item.get("classificacao_ibs_cbs")).isEqualTo("000001");
        // base = 100 - 1,65 - 7,60 - 18,00 = 72,75
        assertThat((BigDecimal) item.get("valor_base_ibs_cbs")).isEqualByComparingTo("72.75");
        assertThat((BigDecimal) item.get("valor_ibs_uf")).isEqualByComparingTo("0.07");
        assertThat((BigDecimal) item.get("valor_ibs")).isEqualByComparingTo("0.07");
        assertThat((BigDecimal) item.get("valor_cbs")).isEqualByComparingTo("0.65");
    }

    @Test
    void produtoSemClassificacaoIbsCbsGeraNotaSemGrupoENuncaBloqueia() {
        empresa("3");
        pedido(8L);
        when(cadastroClient.buscarProduto(8L)).thenReturn(produto(8L, "CST_40", null, null));

        service.gerarDePedido(pedidoId);

        Map<String, Object> item = itemPersistido();
        assertThat(item.get("cst_icms")).isEqualTo("40");
        assertThat(item.get("valor_icms")).isNull();
        assertThat(item.get("cst_ibs_cbs")).isNull();
        assertThat(item.get("valor_ibs")).isNull();
        verify(cadastroClient, never()).buscarAliquotasIbsCbs(any());
    }

    @Test
    void anoSemAliquotaOficialRecusaProdutoClassificadoSemQueimarNumeracao() {
        empresa("3");
        pedido(9L);
        when(cadastroClient.buscarProduto(9L)).thenReturn(produto(9L, "CST_00", "000001", "000"));
        when(cadastroClient.buscarAliquotasIbsCbs(any()))
                .thenThrow(new BusinessException(FiscalErrorCode.FALHA_INTEGRACAO_CADASTRO, "Sem alíquota oficial de IBS/CBS para 2027"));

        assertThatThrownBy(() -> service.gerarDePedido(pedidoId)).isInstanceOf(BusinessException.class);

        verify(cadastroClient, never()).reservarProximoNumeroNfce(anyLong());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM nota_fiscal_consumidor WHERE pedido_id = ?", Integer.class, pedidoId)).isZero();
    }

    @Test
    void cstDeIcmsNaoSuportadoERecusadoSemQueimarNumeracao() {
        empresa("3");
        pedido(11L);
        when(cadastroClient.buscarProduto(11L)).thenReturn(produto(11L, "CST_20", "000001", "000"));

        assertThatThrownBy(() -> service.gerarDePedido(pedidoId)).isInstanceOfSatisfying(BusinessException.class,
                e -> assertThat(e.getErrorCode()).isEqualTo(FiscalErrorCode.NFCE_ITEM_TRIBUTACAO_NAO_SUPORTADA));
        verify(cadastroClient, never()).reservarProximoNumeroNfce(anyLong());
    }

    @Test
    void itemSemProdutoDoErpNoRegimeNormalEhRecusado() {
        empresa("3");
        pedido(null);

        assertThatThrownBy(() -> service.gerarDePedido(pedidoId)).isInstanceOfSatisfying(BusinessException.class,
                e -> assertThat(e.getErrorCode()).isEqualTo(FiscalErrorCode.ITEM_SEM_TRIBUTACAO_CONFIGURADA));
        verify(cadastroClient, never()).reservarProximoNumeroNfce(anyLong());
    }

    @Test
    void simplesContinuaUsandoSoCsosnENaoConsultaProdutoNemIbsCbs() {
        empresa("1");
        ItemPedidoLojaClienteDTO item = new ItemPedidoLojaClienteDTO(1L, 5L, "SKU", "Camiseta", "61091000", "102", null,
                BigDecimal.ONE, new BigDecimal("100.00"), new BigDecimal("100.00"));
        when(lojaVirtualClient.buscarPedido(pedidoId)).thenReturn(new PedidoLojaClienteDTO(pedidoId, 1L, 1L, "Carla", null, null,
                null, null, null, null, null, null, null, "PIX", null, null, new BigDecimal("100.00"), "PAGO", List.of(item)));

        service.gerarDePedido(pedidoId);

        Map<String, Object> persistido = itemPersistido();
        assertThat(persistido.get("csosn")).isEqualTo("102");
        assertThat(persistido.get("cst_icms")).isNull();
        assertThat(persistido.get("cst_ibs_cbs")).isNull();
        verify(cadastroClient, never()).buscarProduto(anyLong());
        verify(cadastroClient, never()).buscarClassificacaoIbsCbs(anyString());
    }
}
