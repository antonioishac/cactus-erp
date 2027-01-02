package br.com.cactusdigital.erp.contabilidade.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cactusdigital.erp.contabilidade.dto.ContabilizarEventoRequest;
import br.com.cactusdigital.erp.contabilidade.dto.PartidaContabilRequest;
import br.com.cactusdigital.erp.contabilidade.entity.EventoContabil;
import br.com.cactusdigital.erp.contabilidade.entity.PlanoConta;
import br.com.cactusdigital.erp.contabilidade.entity.RegraContabilizacaoPartida;
import br.com.cactusdigital.erp.contabilidade.entity.TipoPartida;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class PlanoContasPadraoTest {

    private final RateioPartidasCalculator calculator = new RateioPartidasCalculator();

    @Test
    void contasTemCodigoUnicoEPaiSinteticoAntesDoFilho() {
        var vistas = new HashMap<String, PlanoContasPadrao.Conta>();
        for (var conta : PlanoContasPadrao.contas()) {
            if (conta.codigoPai() != null) {
                assertThat(vistas.get(conta.codigoPai())).as(conta.codigo()).isNotNull()
                        .matches(pai -> !pai.analitica() && pai.tipo() == conta.tipo());
            }
            assertThat(vistas.put(conta.codigo(), conta)).as(conta.codigo()).isNull();
        }
    }

    @Test
    void haUmaRegraPorEventoSoComContasAnaliticas() {
        var analiticas = PlanoContasPadrao.contas().stream().filter(PlanoContasPadrao.Conta::analitica)
                .map(PlanoContasPadrao.Conta::codigo).collect(Collectors.toSet());
        var regras = PlanoContasPadrao.regras();
        assertThat(regras).extracting(PlanoContasPadrao.Regra::evento).containsExactlyInAnyOrder(EventoContabil.values());
        regras.forEach(r -> r.partidas().forEach(p -> assertThat(analiticas).contains(p.conta())));
    }

    @Test
    void todaRegraFechaEmPartidaDobradaComJurosMultaEDesconto() {
        for (var regra : PlanoContasPadrao.regras()) {
            List<RegraContabilizacaoPartida> partidas = regra.partidas().stream()
                    .<RegraContabilizacaoPartida>map(p -> RegraContabilizacaoPartida.builder().tipoPartida(p.tipo()).baseValor(p.base())
                            .percentual(new BigDecimal("100")).conta(PlanoConta.builder().id(1L).build()).build())
                    .toList();
            calculator.validarRegra(partidas);
            // líquido 103 = principal 100 + juros 5 + multa 2 - desconto 4
            var lancadas = calculator.ratear(partidas, new ContabilizarEventoRequest(1L, regra.evento(), 1L,
                    new BigDecimal("103"), LocalDate.of(2027, 1, 2), "D", new BigDecimal("100"), new BigDecimal("5"),
                    new BigDecimal("2"), new BigDecimal("4")));
            assertThat(soma(lancadas, TipoPartida.DEBITO)).as(regra.evento().name())
                    .isEqualByComparingTo(soma(lancadas, TipoPartida.CREDITO)).isPositive();
        }
    }

    private static BigDecimal soma(List<PartidaContabilRequest> partidas, TipoPartida tipo) {
        return partidas.stream().filter(p -> p.tipoPartida() == tipo).map(PartidaContabilRequest::valor)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
