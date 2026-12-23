package br.com.cactusdigital.erp.fiscal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.fiscal.client.dto.AliquotaIbsCbsDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.ClassificacaoIbsCbsDTO;
import br.com.cactusdigital.erp.fiscal.entity.AmbienteFiscal;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalEletronica;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalEletronicaItem;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * CST com grupos próprios (NT 2025.002-RTC v1.61): diferimento (510/515), tributação regular (550, 200022/200024) e
 * redução de alíquota (200) em todas as variantes da tabela. Valores conferidos à mão com as alíquotas de 2026
 * (IBS-UF 0,1%, IBS-Mun 0%, CBS 0,9%); base 1000,00 sem ICMS/PIS/COFINS, salvo onde dito.
 */
class CalculadoraIbsCbsExtensoesTest {

    private static final AliquotaIbsCbsDTO ALIQUOTAS_2026 =
            new AliquotaIbsCbsDTO(2026, new BigDecimal("0.1000"), new BigDecimal("0.0000"), new BigDecimal("0.9000"));
    private static final BigDecimal ZERO = BigDecimal.ZERO;

    private static final ClassificacaoIbsCbsDTO INTEGRAL = classificacao("000001", "000", true, false, ZERO, ZERO, false);
    private static final ClassificacaoIbsCbsDTO DIFERIMENTO = classificacao("510001", "510", true, false, ZERO, ZERO, false);
    private static final ClassificacaoIbsCbsDTO DIFERIMENTO_REDUZIDO =
            classificacao("515001", "515", true, true, new BigDecimal("60"), new BigDecimal("60"), false);
    private static final ClassificacaoIbsCbsDTO SUSPENSAO = classificacao("550001", "550", true, false, ZERO, ZERO, true);
    private static final ClassificacaoIbsCbsDTO REDUCAO_100_REGULAR =
            classificacao("200022", "200", true, true, new BigDecimal("100"), new BigDecimal("100"), true);
    private static final ClassificacaoIbsCbsDTO REDUCAO_100 =
            classificacao("200003", "200", true, true, new BigDecimal("100"), new BigDecimal("100"), false);
    /** 200025: redução de 60% no IBS e de 100% na CBS (percentuais diferentes). */
    private static final ClassificacaoIbsCbsDTO REDUCAO_MISTA =
            classificacao("200025", "200", true, true, new BigDecimal("60"), new BigDecimal("100"), false);
    private static final ClassificacaoIbsCbsDTO REDUCAO_60 =
            classificacao("200028", "200", true, true, new BigDecimal("60"), new BigDecimal("60"), false);

    private final CalculadoraIbsCbs calculadora = new CalculadoraIbsCbs();

    // ---------------------------------------------------------------- diferimento (510/515)

    @Test
    void diferimentoTotalZeraOImpostoDevidoENaoZeraADescricaoDoVDif() {
        // pDif 100%: vDif = vBC × pAliqEfet × 100% → UF 1000 × 0,1% = 1,00; CBS 1000 × 0,9% = 9,00; vIBS e vCBS = 0
        NotaFiscalEletronicaItem item = item(1, "1000.00");
        calculadora.calcularItem(item, DIFERIMENTO, ALIQUOTAS_2026, new ExtensoesIbsCbs(new BigDecimal("100"), null));

        assertThat(item.getValorBaseIbsCbs()).isEqualByComparingTo("1000.00");
        assertThat(item.getPercentualDiferimento()).isEqualByComparingTo("100.0000");
        assertThat(item.getValorDiferimentoIbsUf()).isEqualByComparingTo("1.00");
        assertThat(item.getValorDiferimentoIbsMunicipio()).isEqualByComparingTo("0.00");
        assertThat(item.getValorDiferimentoCbs()).isEqualByComparingTo("9.00");
        assertThat(item.getValorIbsUf()).isEqualByComparingTo("0.00");
        assertThat(item.getValorIbs()).isEqualByComparingTo("0.00");
        assertThat(item.getValorCbs()).isEqualByComparingTo("0.00");
        assertThat(item.getAliquotaEfetivaIbsUf()).as("a alíquota do item continua a da lei").isEqualByComparingTo("0.1000");
    }

    @Test
    void diferimentoParcialSubtraiOVDifDoImposto() {
        // pDif 60%: UF bruto 1,00 − vDif 0,60 = 0,40; CBS bruto 9,00 − vDif 5,40 = 3,60
        NotaFiscalEletronicaItem item = item(1, "1000.00");
        calculadora.calcularItem(item, DIFERIMENTO, ALIQUOTAS_2026, new ExtensoesIbsCbs(new BigDecimal("60"), null));

        assertThat(item.getValorDiferimentoIbsUf()).isEqualByComparingTo("0.60");
        assertThat(item.getValorIbsUf()).isEqualByComparingTo("0.40");
        assertThat(item.getValorDiferimentoCbs()).isEqualByComparingTo("5.40");
        assertThat(item.getValorCbs()).isEqualByComparingTo("3.60");
        assertThat(item.getValorIbs()).isEqualByComparingTo("0.40");
    }

    @Test
    void diferimentoComReducaoUsaAAliquotaEfetiva() {
        // 515, redução 60% → pAliqEfet UF 0,04% / CBS 0,36%; pDif 50%: UF 0,40 − 0,20 = 0,20; CBS 3,60 − 1,80 = 1,80
        NotaFiscalEletronicaItem item = item(1, "1000.00");
        calculadora.calcularItem(item, DIFERIMENTO_REDUZIDO, ALIQUOTAS_2026, new ExtensoesIbsCbs(new BigDecimal("50"), null));

        assertThat(item.getAliquotaEfetivaIbsUf()).isEqualByComparingTo("0.0400");
        assertThat(item.getValorDiferimentoIbsUf()).isEqualByComparingTo("0.20");
        assertThat(item.getValorIbsUf()).isEqualByComparingTo("0.20");
        assertThat(item.getAliquotaEfetivaCbs()).isEqualByComparingTo("0.3600");
        assertThat(item.getValorDiferimentoCbs()).isEqualByComparingTo("1.80");
        assertThat(item.getValorCbs()).isEqualByComparingTo("1.80");
    }

    @Test
    void diferimentoSemPercentualEhRecusado() {
        assertThatThrownBy(() -> calculadora.calcularItem(item(1, "100.00"), DIFERIMENTO, ALIQUOTAS_2026, ExtensoesIbsCbs.NENHUMA))
                .isInstanceOf(BusinessException.class).hasMessageContaining("percentual-diferimento");
    }

    // ---------------------------------------------------------------- tributação regular (550, 200022/200024)

    @Test
    void suspensaoVaiComAliquotaZeroNoGrupoPrincipalEOTributoEmGTribRegular() {
        // UB26-20/UB56-10 (exceção 1): pIBSUF = pCBS = 0; gTribRegular com a classificação regular 000001:
        // vTribRegIBSUF = 1000 × 0,1% = 1,00; vTribRegCBS = 1000 × 0,9% = 9,00 (UB72-10/UB72d-10)
        NotaFiscalEletronicaItem item = item(1, "1000.00");
        calculadora.calcularItem(item, SUSPENSAO, ALIQUOTAS_2026, new ExtensoesIbsCbs(null, INTEGRAL));

        assertThat(item.getValorBaseIbsCbs()).isEqualByComparingTo("1000.00");
        assertThat(item.getAliquotaIbsUf()).isEqualByComparingTo("0");
        assertThat(item.getAliquotaCbs()).isEqualByComparingTo("0");
        assertThat(item.getValorIbsUf()).isEqualByComparingTo("0.00");
        assertThat(item.getValorIbs()).isEqualByComparingTo("0.00");
        assertThat(item.getValorCbs()).isEqualByComparingTo("0.00");
        assertThat(item.getPercentualReducaoIbs()).as("CST 550 não tem gRed").isNull();
        assertThat(item.getCstRegularIbsCbs()).isEqualTo("000");
        assertThat(item.getClassificacaoRegularIbsCbs()).isEqualTo("000001");
        assertThat(item.getAliquotaEfetivaRegIbsUf()).isEqualByComparingTo("0.1000");
        assertThat(item.getValorTributoRegIbsUf()).isEqualByComparingTo("1.00");
        assertThat(item.getValorTributoRegIbsMunicipio()).isEqualByComparingTo("0.00");
        assertThat(item.getAliquotaEfetivaRegCbs()).isEqualByComparingTo("0.9000");
        assertThat(item.getValorTributoRegCbs()).isEqualByComparingTo("9.00");
    }

    @Test
    void tributacaoRegularUsaAReducaoDaClassificacaoRegular() {
        // regular = 200028 (redução 60%): pAliqEfetReg UF 0,04% → 0,40; CBS 0,36% → 3,60
        NotaFiscalEletronicaItem item = item(1, "1000.00");
        calculadora.calcularItem(item, SUSPENSAO, ALIQUOTAS_2026, new ExtensoesIbsCbs(null, REDUCAO_60));

        assertThat(item.getAliquotaEfetivaRegIbsUf()).isEqualByComparingTo("0.0400");
        assertThat(item.getValorTributoRegIbsUf()).isEqualByComparingTo("0.40");
        assertThat(item.getAliquotaEfetivaRegCbs()).isEqualByComparingTo("0.3600");
        assertThat(item.getValorTributoRegCbs()).isEqualByComparingTo("3.60");
        assertThat(item.getValorCbs()).isEqualByComparingTo("0.00");
    }

    @Test
    void reducaoDe100ComTributacaoRegularLevaGRedZeradoEORegularCheio() {
        // 200022 (Zona Franca): CST 200 exige gRed (ind_gRed=1) com pRedAliq 100 → pAliqEfet 0; tributo regular integral
        NotaFiscalEletronicaItem item = item(1, "1000.00");
        calculadora.calcularItem(item, REDUCAO_100_REGULAR, ALIQUOTAS_2026, new ExtensoesIbsCbs(null, INTEGRAL));

        assertThat(item.getPercentualReducaoIbs()).isEqualByComparingTo("100");
        assertThat(item.getAliquotaEfetivaIbsUf()).isEqualByComparingTo("0");
        assertThat(item.getPercentualReducaoCbs()).isEqualByComparingTo("100");
        assertThat(item.getAliquotaEfetivaCbs()).isEqualByComparingTo("0");
        assertThat(item.getValorIbs()).isEqualByComparingTo("0.00");
        assertThat(item.getValorCbs()).isEqualByComparingTo("0.00");
        assertThat(item.getValorTributoRegIbsUf()).isEqualByComparingTo("1.00");
        assertThat(item.getValorTributoRegCbs()).isEqualByComparingTo("9.00");
    }

    @Test
    void tributacaoRegularSemClassificacaoRegularEhRecusada() {
        assertThatThrownBy(() -> calculadora.calcularItem(item(1, "100.00"), SUSPENSAO, ALIQUOTAS_2026, ExtensoesIbsCbs.NENHUMA))
                .isInstanceOf(BusinessException.class).hasMessageContaining("classificacao-regular");
    }

    // ---------------------------------------------------------------- CST 200 (redução de alíquota) sem grupos extras

    @Test
    void reducaoDe100PorCentoZeraOsValoresMasMantemOGRed() {
        NotaFiscalEletronicaItem item = item(1, "1000.00");
        calculadora.calcularItem(item, REDUCAO_100, ALIQUOTAS_2026);

        assertThat(item.getPercentualReducaoIbs()).isEqualByComparingTo("100");
        assertThat(item.getAliquotaEfetivaIbsUf()).isEqualByComparingTo("0");
        assertThat(item.getValorIbs()).isEqualByComparingTo("0.00");
        assertThat(item.getAliquotaEfetivaCbs()).isEqualByComparingTo("0");
        assertThat(item.getValorCbs()).isEqualByComparingTo("0.00");
        assertThat(item.getAliquotaIbsUf()).as("alíquota nominal da lei continua no grupo").isEqualByComparingTo("0.1000");
        assertThat(item.getCstRegularIbsCbs()).isNull();
        assertThat(item.getPercentualDiferimento()).isNull();
    }

    @Test
    void reducaoComPercentuaisDiferentesDeIbsECbs() {
        // 200025: IBS −60% (0,1% → 0,04% → 0,40 sobre 1000) e CBS −100% (0,9% → 0 → 0,00)
        NotaFiscalEletronicaItem item = item(1, "1000.00");
        calculadora.calcularItem(item, REDUCAO_MISTA, ALIQUOTAS_2026);

        assertThat(item.getPercentualReducaoIbs()).isEqualByComparingTo("60");
        assertThat(item.getAliquotaEfetivaIbsUf()).isEqualByComparingTo("0.0400");
        assertThat(item.getValorIbsUf()).isEqualByComparingTo("0.40");
        assertThat(item.getPercentualReducaoCbs()).isEqualByComparingTo("100");
        assertThat(item.getAliquotaEfetivaCbs()).isEqualByComparingTo("0");
        assertThat(item.getValorCbs()).isEqualByComparingTo("0.00");
    }

    // ---------------------------------------------------------------- totais

    @Test
    void totaisSomamDiferimentoDosItensEFicamZeradosSeNenhumDiferiu() {
        NotaFiscalEletronica nota = nota();
        NotaFiscalEletronicaItem a = item(1, "1000.00");
        NotaFiscalEletronicaItem b = item(2, "500.00");
        calculadora.calcularItem(a, DIFERIMENTO, ALIQUOTAS_2026, new ExtensoesIbsCbs(new BigDecimal("60"), null));
        calculadora.calcularItem(b, INTEGRAL, ALIQUOTAS_2026);
        nota.getItens().addAll(List.of(a, b));
        calculadora.totalizar(nota);

        // a: vIBSUF 0,40 / vCBS 3,60 / vDif 0,60 e 5,40; b: 500 × 0,1% = 0,50 / 500 × 0,9% = 4,50
        assertThat(nota.getValorBaseIbsCbs()).isEqualByComparingTo("1500.00");
        assertThat(nota.getValorIbsUf()).isEqualByComparingTo("0.90");
        assertThat(nota.getValorCbs()).isEqualByComparingTo("8.10");
        assertThat(nota.getValorDiferimentoIbsUf()).isEqualByComparingTo("0.60");
        assertThat(nota.getValorDiferimentoIbsMunicipio()).isEqualByComparingTo("0.00");
        assertThat(nota.getValorDiferimentoCbs()).isEqualByComparingTo("5.40");

        NotaFiscalEletronica semDiferimento = nota();
        NotaFiscalEletronicaItem c = item(1, "100.00");
        calculadora.calcularItem(c, INTEGRAL, ALIQUOTAS_2026);
        semDiferimento.getItens().add(c);
        calculadora.totalizar(semDiferimento);
        assertThat(semDiferimento.getValorDiferimentoCbs()).isEqualByComparingTo("0.00");
    }

    @Test
    void recalcularLimpaRestosDeUmCalculoAnterior() {
        NotaFiscalEletronicaItem item = item(1, "1000.00");
        calculadora.calcularItem(item, SUSPENSAO, ALIQUOTAS_2026, new ExtensoesIbsCbs(null, INTEGRAL));
        calculadora.calcularItem(item, INTEGRAL, ALIQUOTAS_2026);

        assertThat(item.getClassificacaoRegularIbsCbs()).isNull();
        assertThat(item.getValorTributoRegCbs()).isNull();
        assertThat(item.getValorCbs()).isEqualByComparingTo("9.00");
    }

    private static ClassificacaoIbsCbsDTO classificacao(String codigo, String cst, boolean exigeGrupo, boolean reducao, BigDecimal ibs,
            BigDecimal cbs, boolean regular) {
        return new ClassificacaoIbsCbsDTO(codigo, cst, exigeGrupo, reducao, ibs, cbs, null, regular, true);
    }

    private static NotaFiscalEletronicaItem item(int numero, String valorTotal) {
        return NotaFiscalEletronicaItem.builder()
                .numeroItem(numero).produtoId((long) numero).descricao("Produto " + numero).ncm("22021000")
                .quantidade(BigDecimal.ONE).valorUnitario(new BigDecimal(valorTotal)).valorTotal(new BigDecimal(valorTotal))
                .valorDesconto(ZERO).cstIcms("40")
                .build();
    }

    private static NotaFiscalEletronica nota() {
        NotaFiscalEletronica nota = NotaFiscalEletronica.builder().empresaId(1L).serie("1").numero(10L)
                .ambiente(AmbienteFiscal.HOMOLOGACAO).valorTotal(new BigDecimal("1500.00")).build();
        nota.setId(42L);
        nota.setDataEmissao(Instant.parse("2026-12-23T15:00:00Z"));
        return nota;
    }
}
