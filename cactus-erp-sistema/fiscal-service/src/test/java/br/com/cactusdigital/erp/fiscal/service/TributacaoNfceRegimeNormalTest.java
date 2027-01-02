package br.com.cactusdigital.erp.fiscal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.fiscal.client.dto.AliquotaIbsCbsDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.ClassificacaoIbsCbsDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.ProdutoFiscalDTO;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalConsumidorItem;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class TributacaoNfceRegimeNormalTest {

    private final TributacaoNfceRegimeNormal tributacao = new TributacaoNfceRegimeNormal();

    private static NotaFiscalConsumidorItem item() {
        NotaFiscalConsumidorItem item = new NotaFiscalConsumidorItem();
        item.setNumeroItem(1);
        item.setValorTotal(new BigDecimal("100.00"));
        return item;
    }

    private static ProdutoFiscalDTO produto(String cst, String icms, String pis, String cofins) {
        return new ProdutoFiscalDTO(1L, null, "P1", "Camiseta", null, "61091000", "UN", cst, null,
                icms == null ? null : new BigDecimal(icms), null, pis == null ? null : new BigDecimal(pis),
                cofins == null ? null : new BigDecimal(cofins), null, null);
    }

    private static final AliquotaIbsCbsDTO ALIQUOTAS_2026 =
            new AliquotaIbsCbsDTO(2026, new BigDecimal("0.1"), BigDecimal.ZERO, new BigDecimal("0.9"));

    @Test
    void icms00CalculaBaseEValorEPisCofinsPorAliquota() {
        NotaFiscalConsumidorItem item = item();
        tributacao.aplicarTributosTradicionais(item, produto("CST_00", "18", "1.65", "7.6"));
        assertThat(item.getCstIcms()).isEqualTo("00");
        assertThat(item.getValorBaseIcms()).isEqualByComparingTo("100.00");
        assertThat(item.getValorIcms()).isEqualByComparingTo("18.00");
        assertThat(item.getCstPis()).isEqualTo("01");
        assertThat(item.getValorPis()).isEqualByComparingTo("1.65");
        assertThat(item.getCstCofins()).isEqualTo("01");
        assertThat(item.getValorCofins()).isEqualByComparingTo("7.60");
    }

    @Test
    void semAliquotaDePisCofinsViraOutrasOperacoes49() {
        NotaFiscalConsumidorItem item = item();
        tributacao.aplicarTributosTradicionais(item, produto("CST_60", null, null, "0"));
        assertThat(item.getCstIcms()).isEqualTo("60");
        assertThat(item.getValorIcms()).isNull();
        assertThat(item.getCstPis()).isEqualTo("49");
        assertThat(item.getValorPis()).isNull();
        assertThat(item.getCstCofins()).isEqualTo("49");
    }

    @Test
    void cstDeIcmsForaDoConjuntoOuAusenteEhRecusado() {
        assertThatThrownBy(() -> tributacao.aplicarTributosTradicionais(item(), produto("CST_20", "18", "1", "1")))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> tributacao.aplicarTributosTradicionais(item(), produto(null, "18", "1", "1")))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> tributacao.aplicarTributosTradicionais(item(), produto("CST_00", null, "1", "1")))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void ibsCbsUsaBaseMenosPisCofinsIcmsEAliquotasDe2026() {
        NotaFiscalConsumidorItem item = item();
        tributacao.aplicarTributosTradicionais(item, produto("CST_00", "18", "1.65", "7.6"));
        tributacao.calcularIbsCbs(item, new ClassificacaoIbsCbsDTO("000001", "000", true, false, null, null, null), ALIQUOTAS_2026);
        assertThat(item.getCstIbsCbs()).isEqualTo("000");
        assertThat(item.getClassificacaoIbsCbs()).isEqualTo("000001");
        assertThat(item.getValorBaseIbsCbs()).isEqualByComparingTo("72.75");
        assertThat(item.getValorIbsUf()).isEqualByComparingTo("0.07");
        assertThat(item.getValorIbsMunicipio()).isEqualByComparingTo("0.00");
        assertThat(item.getValorIbs()).isEqualByComparingTo("0.07");
        assertThat(item.getValorCbs()).isEqualByComparingTo("0.65");
    }

    @Test
    void isencaoSemGrupoDeTributacaoFicaSoComCstEClassificacao() {
        NotaFiscalConsumidorItem item = item();
        tributacao.calcularIbsCbs(item, new ClassificacaoIbsCbsDTO("400001", "400", false, false, null, null, null), null);
        assertThat(item.getCstIbsCbs()).isEqualTo("400");
        assertThat(item.getValorBaseIbsCbs()).isNull();
        assertThat(item.getValorIbs()).isNull();
        assertThat(item.getValorCbs()).isNull();
    }

    @Test
    void classificacaoComReducaoOuRestricaoNaoEEmitivel() {
        assertThat(TributacaoNfceRegimeNormal.classificacaoEmitivel(
                new ClassificacaoIbsCbsDTO("000001", "000", true, false, null, null, null))).isTrue();
        assertThat(TributacaoNfceRegimeNormal.classificacaoEmitivel(
                new ClassificacaoIbsCbsDTO("200001", "200", true, true, new BigDecimal("60"), new BigDecimal("60"), null))).isFalse();
        assertThat(TributacaoNfceRegimeNormal.classificacaoEmitivel(
                new ClassificacaoIbsCbsDTO("510001", "510", true, false, null, null, "diferimento"))).isFalse();
    }

    @Test
    void aposOFimDoPisCofinsOItemSaiSemEles() {
        var item = item();
        tributacao.aplicarTributosTradicionais(item, produto("CST_00", "18", "1.65", "7.6"), false);

        assertThat(item.getCstPis()).isNull();
        assertThat(item.getValorPis()).isNull();
        assertThat(item.getValorCofins()).isNull();
        assertThat(item.getValorIcms()).isEqualByComparingTo("18");
        VigenciaPisCofins vigencia = VigenciaPisCofins.padrao();
        assertThat(vigencia.vigente(java.time.LocalDate.of(2027, 2, 28))).isTrue();
        assertThat(vigencia.vigente(java.time.LocalDate.of(2027, 3, 1))).isFalse();
    }
}
