package br.com.cactusdigital.erp.contabilidade.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.contabilidade.dto.ContabilizarEventoRequest;
import br.com.cactusdigital.erp.contabilidade.dto.PartidaContabilRequest;
import br.com.cactusdigital.erp.contabilidade.entity.BaseValorPartida;
import br.com.cactusdigital.erp.contabilidade.entity.CentroCusto;
import br.com.cactusdigital.erp.contabilidade.entity.EventoContabil;
import br.com.cactusdigital.erp.contabilidade.entity.PlanoConta;
import br.com.cactusdigital.erp.contabilidade.entity.RegraContabilizacaoPartida;
import br.com.cactusdigital.erp.contabilidade.entity.TipoPartida;
import br.com.cactusdigital.erp.contabilidade.exception.ContabilidadeErrorCode;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class RateioPartidasCalculatorTest {

    private final RateioPartidasCalculator calculator = new RateioPartidasCalculator();

    private static RegraContabilizacaoPartida p(int ordem, TipoPartida tipo, long conta, Long centro, BaseValorPartida base, String pct) {
        return RegraContabilizacaoPartida.builder()
                .ordem(ordem).tipoPartida(tipo).conta(PlanoConta.builder().id(conta).build())
                .centroCusto(centro == null ? null : CentroCusto.builder().id(centro).build())
                .baseValor(base).percentual(new BigDecimal(pct)).build();
    }

    private static ContabilizarEventoRequest evento(String valor, String principal, String juros, String multa, String desconto) {
        return new ContabilizarEventoRequest(1L, EventoContabil.CONTA_RECEBER_BAIXADA, 7L, new BigDecimal(valor),
                LocalDate.of(2026, 12, 1), "T-1",
                principal == null ? null : new BigDecimal(principal), juros == null ? null : new BigDecimal(juros),
                multa == null ? null : new BigDecimal(multa), desconto == null ? null : new BigDecimal(desconto));
    }

    private static BigDecimal soma(List<PartidaContabilRequest> partidas, TipoPartida tipo) {
        return partidas.stream().filter(x -> x.tipoPartida() == tipo).map(PartidaContabilRequest::valor)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Test
    void rateiaDebitoEntreCentrosDeCustoComDiferencaDeCentavosNaUltima() {
        var regra = List.of(
                p(0, TipoPartida.DEBITO, 10, 1L, BaseValorPartida.TOTAL, "33.333333"),
                p(1, TipoPartida.DEBITO, 10, 2L, BaseValorPartida.TOTAL, "33.333333"),
                p(2, TipoPartida.DEBITO, 10, 3L, BaseValorPartida.TOTAL, "33.333334"),
                p(3, TipoPartida.CREDITO, 20, null, BaseValorPartida.TOTAL, "100"));
        calculator.validarRegra(regra);

        var partidas = calculator.ratear(regra, evento("100.00", null, null, null, null));

        var debitos = partidas.stream().filter(x -> x.tipoPartida() == TipoPartida.DEBITO).toList();
        assertThat(debitos).extracting(PartidaContabilRequest::valor)
                .usingComparatorForType(BigDecimal::compareTo, BigDecimal.class)
                .containsExactly(new BigDecimal("33.33"), new BigDecimal("33.33"), new BigDecimal("33.34"));
        assertThat(debitos).extracting(PartidaContabilRequest::centroCustoId).containsExactly(1L, 2L, 3L);
        assertThat(soma(partidas, TipoPartida.DEBITO)).isEqualByComparingTo("100.00");
        assertThat(soma(partidas, TipoPartida.CREDITO)).isEqualByComparingTo("100.00");
    }

    @Test
    void rateioDe3PartesIguaisEmValorNaoDivisivelFechaExato() {
        var regra = List.of(
                p(0, TipoPartida.DEBITO, 10, 1L, BaseValorPartida.TOTAL, "33.33"),
                p(1, TipoPartida.DEBITO, 10, 2L, BaseValorPartida.TOTAL, "33.33"),
                p(2, TipoPartida.DEBITO, 10, 3L, BaseValorPartida.TOTAL, "33.34"),
                p(3, TipoPartida.CREDITO, 20, null, BaseValorPartida.TOTAL, "100"));

        var partidas = calculator.ratear(regra, evento("0.05", null, null, null, null));

        assertThat(soma(partidas, TipoPartida.DEBITO)).isEqualByComparingTo("0.05");
        assertThat(soma(partidas, TipoPartida.CREDITO)).isEqualByComparingTo("0.05");
        assertThat(partidas).allSatisfy(x -> assertThat(x.valor().signum()).isPositive());
    }

    @Test
    void valorCompostoPrincipalJurosMultaDescontoEmContasDistintas() {
        // Recebimento: D Caixa (TOTAL), D Descontos concedidos (DESCONTO) / C Clientes (PRINCIPAL), C Juros (JUROS), C Multa (MULTA)
        var regra = List.of(
                p(0, TipoPartida.DEBITO, 1, null, BaseValorPartida.TOTAL, "100"),
                p(1, TipoPartida.DEBITO, 2, null, BaseValorPartida.DESCONTO, "100"),
                p(2, TipoPartida.CREDITO, 3, null, BaseValorPartida.PRINCIPAL, "100"),
                p(3, TipoPartida.CREDITO, 4, null, BaseValorPartida.JUROS, "100"),
                p(4, TipoPartida.CREDITO, 5, null, BaseValorPartida.MULTA, "100"));
        calculator.validarRegra(regra);

        // 1000 + 50 + 20 - 30 = 1040
        var partidas = calculator.ratear(regra, evento("1040.00", "1000.00", "50.00", "20.00", "30.00"));

        assertThat(partidas).hasSize(5);
        assertThat(soma(partidas, TipoPartida.DEBITO)).isEqualByComparingTo("1070.00");
        assertThat(soma(partidas, TipoPartida.CREDITO)).isEqualByComparingTo("1070.00");
    }

    @Test
    void componenteZeradoNaoGeraPartida() {
        var regra = List.of(
                p(0, TipoPartida.DEBITO, 1, null, BaseValorPartida.TOTAL, "100"),
                p(1, TipoPartida.CREDITO, 3, null, BaseValorPartida.PRINCIPAL, "100"),
                p(2, TipoPartida.CREDITO, 4, null, BaseValorPartida.JUROS, "100"));

        var partidas = calculator.ratear(regra, evento("200.00", null, null, null, null));

        assertThat(partidas).hasSize(2);
        assertThat(partidas).allSatisfy(x -> assertThat(x.valor()).isEqualByComparingTo("200.00"));
    }

    @Test
    void principalAusenteEhDerivadoDoValor() {
        var bases = calculator.calcularBases(evento("110.00", null, "10.00", null, null));
        assertThat(bases.get(BaseValorPartida.PRINCIPAL)).isEqualByComparingTo("100.00");
    }

    @Test
    void componentesQueNaoFechamComOValorSaoRecusados() {
        assertThatThrownBy(() -> calculator.calcularBases(evento("100.00", "90.00", "5.00", null, null)))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ContabilidadeErrorCode.EVENTO_COMPONENTES_INCONSISTENTES);
    }

    @Test
    void percentuaisDoGrupoPrecisamSomar100() {
        var regra = List.of(
                p(0, TipoPartida.DEBITO, 10, 1L, BaseValorPartida.TOTAL, "60"),
                p(1, TipoPartida.DEBITO, 10, 2L, BaseValorPartida.TOTAL, "30"),
                p(2, TipoPartida.CREDITO, 20, null, BaseValorPartida.TOTAL, "100"));

        assertThatThrownBy(() -> calculator.validarRegra(regra))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ContabilidadeErrorCode.REGRA_RATEIO_PERCENTUAL_INVALIDO);
    }

    @Test
    void partidaDobradaDaRegraPrecisaFechar() {
        // D TOTAL / C PRINCIPAL: só fecha se não houver juros/multa/desconto -> não é provável, recusa
        var regra = List.of(
                p(0, TipoPartida.DEBITO, 1, null, BaseValorPartida.TOTAL, "100"),
                p(1, TipoPartida.CREDITO, 3, null, BaseValorPartida.PRINCIPAL, "100"));

        assertThatThrownBy(() -> calculator.validarRegra(regra))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ContabilidadeErrorCode.REGRA_PARTIDA_DOBRADA_DIVERGENTE);
    }

    @Test
    void regraPrecisaDeDebitoECredito() {
        var regra = List.of(p(0, TipoPartida.DEBITO, 1, null, BaseValorPartida.TOTAL, "100"));

        assertThatThrownBy(() -> calculator.validarRegra(regra))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ContabilidadeErrorCode.REGRA_PARTIDAS_SEM_DEBITO_OU_CREDITO);
    }
}
