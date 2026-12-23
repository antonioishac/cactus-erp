package br.com.cactusdigital.erp.fiscal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.PedidoLojaClienteDTO;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalConsumidor;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalConsumidorItem;
import java.math.BigDecimal;
import java.util.List;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

/** INI da NFC-e no Regime Normal (CRT 3), campo a campo — e o caminho Simples intocado. */
class NfceIniBuilderRegimeNormalTest {

    private static final String CRLF = "\r\n";
    private final NfceIniBuilder builder = new NfceIniBuilder();

    private static PedidoLojaClienteDTO pedido() {
        return new PedidoLojaClienteDTO(3L, 1L, 1L, "Carla", null, null, null, null, null, null,
                null, null, null, "PIX", null, null, new BigDecimal("100.00"), "PAGO", List.of());
    }

    private static EmpresaFiscalDTO normal() {
        EmpresaFiscalDTO e = mock(EmpresaFiscalDTO.class);
        when(e.crt()).thenReturn("3");
        return e;
    }

    /** Item de R$ 100,00: ICMS 00 18%, PIS 1,65%, COFINS 7,6%, IBS/CBS CST 000 / cClassTrib 000001 (alíquotas 2026). */
    private static NotaFiscalConsumidor nota(Consumer<NotaFiscalConsumidorItem> ajuste) {
        NotaFiscalConsumidor nota = new NotaFiscalConsumidor();
        nota.setId(1L);
        nota.setSerie("1");
        nota.setNumero(10L);
        nota.setValorTotal(new BigDecimal("100.00"));
        NotaFiscalConsumidorItem item = new NotaFiscalConsumidorItem();
        item.setNumeroItem(1);
        item.setDescricao("Camiseta");
        item.setNcm("61091000");
        item.setQuantidade(BigDecimal.ONE);
        item.setValorUnitario(new BigDecimal("100.00"));
        item.setValorTotal(new BigDecimal("100.00"));
        item.setCstIcms("00");
        item.setAliquotaIcms(new BigDecimal("18.0000"));
        item.setValorBaseIcms(new BigDecimal("100.00"));
        item.setValorIcms(new BigDecimal("18.000000"));
        item.setCstPis("01");
        item.setAliquotaPis(new BigDecimal("1.6500"));
        item.setValorPis(new BigDecimal("1.650000"));
        item.setCstCofins("01");
        item.setAliquotaCofins(new BigDecimal("7.6000"));
        item.setValorCofins(new BigDecimal("7.600000"));
        item.setCstIbsCbs("000");
        item.setClassificacaoIbsCbs("000001");
        item.setValorBaseIbsCbs(new BigDecimal("72.75"));
        item.setAliquotaIbsUf(new BigDecimal("0.1000"));
        item.setValorIbsUf(new BigDecimal("0.07"));
        item.setAliquotaIbsMunicipio(new BigDecimal("0.0000"));
        item.setValorIbsMunicipio(new BigDecimal("0.00"));
        item.setValorIbs(new BigDecimal("0.07"));
        item.setAliquotaCbs(new BigDecimal("0.9000"));
        item.setValorCbs(new BigDecimal("0.65"));
        ajuste.accept(item);
        nota.getItens().add(item);
        return nota;
    }

    @Test
    void icms00SaiComCstBaseAliquotaEValorEsemCsosn() {
        String ini = builder.construirIniNfce(nota(i -> { }), normal(), pedido());
        assertThat(ini).contains("[ICMS001]" + CRLF + "CST=00" + CRLF + "Origem=0" + CRLF + "ValorBase=100.00" + CRLF
                + "Aliquota=18.0000" + CRLF + "Valor=18.000000" + CRLF).doesNotContain("CSOSN");
    }

    @Test
    void icms40_41_60SaemSoComCst() {
        for (String cst : List.of("40", "41", "60")) {
            String ini = builder.construirIniNfce(nota(i -> {
                i.setCstIcms(cst);
                i.setAliquotaIcms(null);
                i.setValorBaseIcms(null);
                i.setValorIcms(null);
            }), normal(), pedido());
            assertThat(ini).contains("[ICMS001]" + CRLF + "CST=" + cst + CRLF + "Origem=0" + CRLF + "[PIS001]");
        }
    }

    @Test
    void pisCofinsTributadosPorAliquota() {
        String ini = builder.construirIniNfce(nota(i -> { }), normal(), pedido());
        assertThat(ini).contains("[PIS001]" + CRLF + "CST=01" + CRLF + "ValorBase=100.00" + CRLF + "Aliquota=1.6500" + CRLF + "Valor=1.650000" + CRLF)
                .contains("[COFINS001]" + CRLF + "CST=01" + CRLF + "ValorBase=100.00" + CRLF + "Aliquota=7.6000" + CRLF + "Valor=7.600000" + CRLF);
    }

    @Test
    void pisCofinsNaoTributadosSaemSoComCst() {
        for (String cst : List.of("04", "05", "06", "07", "08", "09")) {
            String ini = builder.construirIniNfce(nota(i -> {
                i.setCstPis(cst);
                i.setCstCofins(cst);
                i.setAliquotaPis(null);
                i.setAliquotaCofins(null);
                i.setValorPis(null);
                i.setValorCofins(null);
            }), normal(), pedido());
            assertThat(ini).contains("[PIS001]" + CRLF + "CST=" + cst + CRLF + "[COFINS001]" + CRLF + "CST=" + cst + CRLF + "[");
        }
    }

    @Test
    void pisCofinsOutrasOperacoesComESemAliquota() {
        String sem = builder.construirIniNfce(nota(i -> {
            i.setCstPis("49");
            i.setCstCofins("49");
            i.setAliquotaPis(null);
            i.setAliquotaCofins(null);
            i.setValorPis(null);
            i.setValorCofins(null);
        }), normal(), pedido());
        assertThat(sem).contains("[PIS001]" + CRLF + "CST=49" + CRLF + "[COFINS001]" + CRLF + "CST=49" + CRLF + "[");
        String com = builder.construirIniNfce(nota(i -> {
            i.setCstPis("99");
            i.setCstCofins("99");
        }), normal(), pedido());
        assertThat(com).contains("[PIS001]" + CRLF + "CST=99" + CRLF + "ValorBase=100.00" + CRLF + "Aliquota=1.6500" + CRLF + "Valor=1.650000" + CRLF);
    }

    @Test
    void cstDePisPorQuantidadeEhRecusado() {
        assertThatThrownBy(() -> builder.construirIniNfce(nota(i -> i.setCstPis("03")), normal(), pedido()))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void itemSemTributacaoDeRegimeNormalEhRecusadoEmVezDeSairComoSimples() {
        assertThatThrownBy(() -> builder.construirIniNfce(nota(i -> i.setCstIcms(null)), normal(), pedido()))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void totaisDeIcmsPisCofins() {
        String ini = builder.construirIniNfce(nota(i -> { }), normal(), pedido());
        assertThat(ini).contains("[Total]" + CRLF + "BaseICMS=100.00" + CRLF + "ValorICMS=18.000000" + CRLF + "ValorProduto=100.00" + CRLF
                + "ValorPIS=1.650000" + CRLF + "ValorCOFINS=7.600000" + CRLF + "ValorNota=100.00" + CRLF);
    }

    @Test
    void ibsCbsFicaForaDoIniComAFlagDesligada() {
        String ini = builder.construirIniNfce(nota(i -> { }), normal(), pedido());
        assertThat(ini).doesNotContain("IBSCBS").doesNotContain("cClassTrib");
    }

    @Test
    void ibsCbsEntraNoIniSoComAFlagLigada() {
        String ini = new NfceIniBuilder(true).construirIniNfce(nota(i -> { }), normal(), pedido());
        assertThat(ini).contains("[IBSCBS001]" + CRLF + "CST=000" + CRLF + "cClassTrib=000001" + CRLF + "vBC=72.75" + CRLF
                        + "pIBSUF=0.1000" + CRLF + "vIBSUF=0.07" + CRLF + "pIBSMun=0.0000" + CRLF + "vIBSMun=0.00" + CRLF
                        + "vIBS=0.07" + CRLF + "pCBS=0.9000" + CRLF + "vCBS=0.65" + CRLF)
                .contains("[IBSCBSTot]" + CRLF + "vBCIBSCBS=72.75" + CRLF + "vIBSUF=0.07" + CRLF + "vIBSMun=0.00" + CRLF
                        + "vIBS=0.07" + CRLF + "vCBS=0.65" + CRLF);
    }

    @Test
    void semClassificacaoNaoGeraGrupoMesmoComAFlagLigada() {
        String ini = new NfceIniBuilder(true).construirIniNfce(nota(i -> {
            i.setCstIbsCbs(null);
            i.setClassificacaoIbsCbs(null);
            i.setValorBaseIbsCbs(null);
        }), normal(), pedido());
        assertThat(ini).doesNotContain("IBSCBS");
    }

    @Test
    void isencaoLevaSoCstEClassificacaoESemTotal() {
        String ini = new NfceIniBuilder(true).construirIniNfce(nota(i -> {
            i.setCstIbsCbs("400");
            i.setClassificacaoIbsCbs("400001");
            i.setValorBaseIbsCbs(null);
        }), normal(), pedido());
        assertThat(ini).contains("[IBSCBS001]" + CRLF + "CST=400" + CRLF + "cClassTrib=400001" + CRLF + "[")
                .doesNotContain("IBSCBSTot");
    }

    @Test
    void simplesContinuaIntactoSemChavesDeRegimeNormalNemIbsCbs() {
        NotaFiscalConsumidor nota = new NotaFiscalConsumidor();
        nota.setId(1L);
        nota.setSerie("1");
        nota.setNumero(10L);
        nota.setValorTotal(new BigDecimal("100.00"));
        NotaFiscalConsumidorItem item = new NotaFiscalConsumidorItem();
        item.setNumeroItem(1);
        item.setDescricao("Camiseta");
        item.setNcm("61091000");
        item.setCsosn("102");
        item.setQuantidade(BigDecimal.ONE);
        item.setValorUnitario(new BigDecimal("100.00"));
        item.setValorTotal(new BigDecimal("100.00"));
        nota.getItens().add(item);

        String ini = new NfceIniBuilder(true).construirIniNfce(nota, mock(EmpresaFiscalDTO.class), pedido());
        assertThat(ini).contains("[ICMS001]" + CRLF + "CSOSN=102" + CRLF + "Origem=0" + CRLF + "[PIS001]" + CRLF + "CST=49" + CRLF
                        + "[COFINS001]" + CRLF + "CST=49" + CRLF)
                .contains("[Total]" + CRLF + "ValorProduto=100.00" + CRLF + "ValorNota=100.00" + CRLF)
                .doesNotContain("IBSCBS").doesNotContain("BaseICMS");
    }
}
