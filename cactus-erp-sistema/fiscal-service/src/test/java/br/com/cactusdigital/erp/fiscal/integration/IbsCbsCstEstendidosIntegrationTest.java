package br.com.cactusdigital.erp.fiscal.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.fiscal.client.CadastroClient;
import br.com.cactusdigital.erp.fiscal.client.VendaClient;
import br.com.cactusdigital.erp.fiscal.client.dto.AliquotaIbsCbsDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.ClassificacaoIbsCbsDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaConfiguracaoFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.ProdutoFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.VendaClienteDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.VendaItemClienteDTO;
import br.com.cactusdigital.erp.fiscal.dto.NotaFiscalEletronicaItemResponse;
import br.com.cactusdigital.erp.fiscal.dto.NotaFiscalEletronicaResponse;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalEletronica;
import br.com.cactusdigital.erp.fiscal.sefaz.EmissorNfe;
import br.com.cactusdigital.erp.fiscal.sefaz.EventosNfe;
import br.com.cactusdigital.erp.fiscal.sefaz.RetornoSefazNfe;
import br.com.cactusdigital.erp.fiscal.service.NotaFiscalEletronicaService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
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
 * CST com grupos próprios (diferimento 510 e tributação regular 550) com o contexto Spring real: o binding de
 * {@code cactus.fiscal.ibs-cbs.*}, a migration V16 (validada pelo Hibernate em {@code ddl-auto=validate}), a composição
 * da NF-e a partir da venda, o recálculo na emissão e a recusa 422 dos CST sem fonte de dado (620) antes de reservar
 * número. Cadastro e vendas são mocks; nada vai à SEFAZ.
 */
@Testcontainers
@SpringBootTest
class IbsCbsCstEstendidosIntegrationTest {

    @Container
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0.22");

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("cactus.fiscal.ibs-cbs.cst-estendidos-habilitado", () -> "true");
        registry.add("cactus.fiscal.ibs-cbs.percentual-diferimento", () -> "60");
        registry.add("cactus.fiscal.ibs-cbs.classificacao-regular", () -> "000001");
    }

    @MockitoBean CadastroClient cadastroClient;
    @MockitoBean VendaClient vendaClient;
    @MockitoBean EmissorNfe emissorNfe;
    @MockitoBean EventosNfe eventosNfe;

    @Autowired JdbcTemplate jdbc;
    @Autowired NotaFiscalEletronicaService service;

    private static final BigDecimal ZERO = BigDecimal.ZERO;

    @Test
    void diferimentoESuspensaoSaoComposTosPersistidosERecalculadosNaEmissao() {
        prepararCadastro();
        when(vendaClient.buscarVenda(7101L)).thenReturn(venda(7101L, 101L, 102L));

        NotaFiscalEletronicaResponse rascunho = service.gerarDeVenda(7101L);

        // 510 (pDif 60%): UF 1000 × 0,1% = 1,00 − 0,60 = 0,40; CBS 9,00 − 5,40 = 3,60. 550: tudo zero + gTribRegular 1,00 / 9,00
        NotaFiscalEletronicaItemResponse diferido = item(rascunho, 1);
        assertThat(diferido.cstIbsCbs()).isEqualTo("510");
        assertThat(diferido.percentualDiferimento()).isEqualByComparingTo("60");
        assertThat(diferido.valorDiferimentoIbsUf()).isEqualByComparingTo("0.60");
        assertThat(diferido.valorIbsUf()).isEqualByComparingTo("0.40");
        assertThat(diferido.valorDiferimentoCbs()).isEqualByComparingTo("5.40");
        assertThat(diferido.valorCbs()).isEqualByComparingTo("3.60");
        NotaFiscalEletronicaItemResponse suspenso = item(rascunho, 2);
        assertThat(suspenso.cstIbsCbs()).isEqualTo("550");
        assertThat(suspenso.valorCbs()).isEqualByComparingTo("0.00");
        assertThat(suspenso.classificacaoRegularIbsCbs()).isEqualTo("000001");
        assertThat(suspenso.valorTributoRegIbsUf()).isEqualByComparingTo("1.00");
        assertThat(suspenso.valorTributoRegCbs()).isEqualByComparingTo("9.00");
        assertThat(rascunho.valorDiferimentoIbsUf()).isEqualByComparingTo("0.60");
        assertThat(rascunho.valorDiferimentoCbs()).isEqualByComparingTo("5.40");
        assertThat(rascunho.valorBaseIbsCbs()).isEqualByComparingTo("2000.00");

        // persistido no banco (colunas da V16, Hibernate em ddl-auto=validate)
        assertThat(jdbc.queryForObject("SELECT valor_diferimento_cbs FROM nota_fiscal_eletronica WHERE id = ?", BigDecimal.class, rascunho.id()))
                .isEqualByComparingTo("5.40");
        assertThat(jdbc.queryForObject("""
                SELECT valor_tributo_reg_cbs FROM nota_fiscal_eletronica_item WHERE nota_fiscal_id = ? AND numero_item = 2
                """, BigDecimal.class, rascunho.id())).isEqualByComparingTo("9.00");

        // emissão: recalcula com as alíquotas do ano da emissão e entrega ao emissor a nota já com os grupos
        when(emissorNfe.autorizar(any(), any(), any(), any(), any(), any()))
                .thenReturn(new RetornoSefazNfe(RetornoSefazNfe.Resultado.AUTORIZADA, "1".repeat(44), "135", "100", "Autorizado", null));
        service.emitir(rascunho.id());
        ArgumentCaptor<NotaFiscalEletronica> capturada = ArgumentCaptor.forClass(NotaFiscalEletronica.class);
        verify(emissorNfe).autorizar(capturada.capture(), any(), any(), any(), any(), any());
        assertThat(capturada.getValue().getItens()).extracting(i -> i.getCstIbsCbs()).containsExactly("510", "550");
        assertThat(capturada.getValue().getItens().get(0).getValorDiferimentoIbsUf()).isEqualByComparingTo("0.60");
        assertThat(capturada.getValue().getItens().get(1).getClassificacaoRegularIbsCbs()).isEqualTo("000001");
    }

    @Test
    void cstSemFonteDeDadoEhRecusadoAntesDeReservarNumero() {
        prepararCadastro();
        when(vendaClient.buscarVenda(7102L)).thenReturn(venda(7102L, 101L, 103L));

        assertThatThrownBy(() -> service.gerarDeVenda(7102L))
                .isInstanceOf(BusinessException.class).hasMessageContaining("620001").hasMessageContaining("monofásica");
        verify(cadastroClient, never()).reservarProximoNumeroNfe(any());
    }

    @Test
    void regularInvalidaConfiguradaEhRecusadaComMotivo() {
        prepararCadastro();
        // a classificação "regular" configurada (000001) volta como uma tributação regular: não pode ser a própria regular
        when(cadastroClient.buscarClassificacaoIbsCbs("000001")).thenReturn(
                new ClassificacaoIbsCbsDTO("000001", "000", true, false, ZERO, ZERO, null, true, true));
        when(vendaClient.buscarVenda(7103L)).thenReturn(venda(7103L, 102L, 102L));

        assertThatThrownBy(() -> service.gerarDeVenda(7103L))
                .isInstanceOf(BusinessException.class).hasMessageContaining("classificação regular 000001");
        verify(cadastroClient, never()).reservarProximoNumeroNfe(any());
    }

    private void prepararCadastro() {
        when(cadastroClient.buscarEmpresa(any())).thenReturn(new EmpresaFiscalDTO(1L, "Cactus Digital Ltda", "Cactus", "11222333000181",
                "111222333444", "3", "1133334444", "Rua das Flores", "100", null, "Centro", "01001000", "Sao Paulo", "SP", 3550308, 35));
        when(cadastroClient.buscarProduto(101L)).thenReturn(produto(101L, "510001"));
        when(cadastroClient.buscarProduto(102L)).thenReturn(produto(102L, "550001"));
        when(cadastroClient.buscarProduto(103L)).thenReturn(produto(103L, "620001"));
        when(cadastroClient.buscarClassificacaoIbsCbs("510001")).thenReturn(
                new ClassificacaoIbsCbsDTO("510001", "510", true, false, ZERO, ZERO, null, false, true));
        when(cadastroClient.buscarClassificacaoIbsCbs("550001")).thenReturn(
                new ClassificacaoIbsCbsDTO("550001", "550", true, false, ZERO, ZERO, null, true, true));
        when(cadastroClient.buscarClassificacaoIbsCbs("620001")).thenReturn(
                new ClassificacaoIbsCbsDTO("620001", "620", false, false, ZERO, ZERO, null, false, true));
        when(cadastroClient.buscarClassificacaoIbsCbs("000001")).thenReturn(
                new ClassificacaoIbsCbsDTO("000001", "000", true, false, ZERO, ZERO, null, false, true));
        when(cadastroClient.buscarAliquotasIbsCbs(any(LocalDate.class)))
                .thenReturn(new AliquotaIbsCbsDTO(2026, new BigDecimal("0.1000"), new BigDecimal("0.0000"), new BigDecimal("0.9000")));
        when(cadastroClient.reservarProximoNumeroNfe(any())).thenReturn(new EmpresaConfiguracaoFiscalDTO(1L, null, null, "HOMOLOGACAO",
                "1", 51L, null, null, null, null, null, null, null, null));
    }

    private static ProdutoFiscalDTO produto(long id, String classificacao) {
        return new ProdutoFiscalDTO(id, null, "P" + id, "Produto " + id, null, "22021000", "UN", "CST_40", null, null, null, null, null,
                classificacao.substring(0, 3), classificacao);
    }

    private static VendaClienteDTO venda(long id, long produtoA, long produtoB) {
        return new VendaClienteDTO(id, 1L, 2L, null, null, LocalDate.of(2026, 12, 23), new BigDecimal("2000.00"), ZERO,
                new BigDecimal("2000.00"), "CONFIRMADA", List.of(
                        new VendaItemClienteDTO(1L, produtoA, BigDecimal.ONE, new BigDecimal("1000.00"), new BigDecimal("1000.00"), ZERO),
                        new VendaItemClienteDTO(2L, produtoB, BigDecimal.ONE, new BigDecimal("1000.00"), new BigDecimal("1000.00"), ZERO)), null);
    }

    private static NotaFiscalEletronicaItemResponse item(NotaFiscalEletronicaResponse nota, int numero) {
        return nota.itens().stream().filter(i -> i.numeroItem() == numero).findFirst().orElseThrow();
    }
}
