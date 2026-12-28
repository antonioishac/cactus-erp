package br.com.cactusdigital.erp.contabilidade.service;

import br.com.cactusdigital.erp.contabilidade.entity.LancamentoContabil;
import br.com.cactusdigital.erp.contabilidade.entity.PartidaContabil;
import br.com.cactusdigital.erp.contabilidade.entity.PlanoConta;
import br.com.cactusdigital.erp.contabilidade.entity.TipoPartida;
import br.com.cactusdigital.erp.contabilidade.repository.LancamentoContabilRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ExportacaoLancamentosServiceTest {

    @Test
    void umaLinhaPorPartidaSemFormulaDePlanilha() {
        var repository = mock(LancamentoContabilRepository.class);
        var inicio = LocalDate.of(2026, 3, 1);
        var lancamento = LancamentoContabil.builder().empresaId(1L).dataLancamento(inicio).historico("=1+1;x").build();
        lancamento.getPartidas().add(PartidaContabil.builder().lancamentoContabil(lancamento)
                .conta(PlanoConta.builder().codigo("1.1").nome("Caixa").build())
                .tipoPartida(TipoPartida.DEBITO).valor(new BigDecimal("10.5")).build());
        when(repository.buscarLancadosNoPeriodoComPartidas(1L, inicio, inicio)).thenReturn(List.of(lancamento));

        String csv = new String(new ExportacaoLancamentosService(repository).gerarCsv(1L, inicio, inicio), StandardCharsets.UTF_8);

        assertThat(csv).contains(";01/03/2026;D;1.1;;Caixa;;10,50;\"'=1+1;x\";");
        assertThat(csv.split("\r\n")).hasSize(2);
    }
}
