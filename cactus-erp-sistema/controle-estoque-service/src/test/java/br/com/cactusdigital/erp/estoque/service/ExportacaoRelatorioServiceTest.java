package br.com.cactusdigital.erp.estoque.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cactusdigital.erp.estoque.dto.CentralRelatorioRequest;
import br.com.cactusdigital.erp.estoque.entity.ExportacaoRelatorio.Frequencia;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import org.junit.jupiter.api.Test;

class ExportacaoRelatorioServiceTest {

    @Test
    void periodoDoAgendamentoTerminaOntemComAMesmaDuracao() {
        var pedido = new CentralRelatorioRequest(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 7), null, null,
                null, null, null);

        var novo = ExportacaoRelatorioService.atualizarPeriodo(pedido, LocalDate.of(2026, 3, 10));

        assertThat(novo.dataInicio()).isEqualTo(LocalDate.of(2026, 3, 3));
        assertThat(novo.dataFim()).isEqualTo(LocalDate.of(2026, 3, 9));
    }

    @Test
    void proximaExecucaoAsSeisDaManha() {
        var zona = ZoneId.of("America/Sao_Paulo");
        var agora = ZonedDateTime.of(2026, 1, 31, 22, 0, 0, 0, zona);

        assertThat(ExportacaoRelatorioService.proxima(Frequencia.MENSAL, agora))
                .isEqualTo(ZonedDateTime.of(2026, 2, 28, 6, 0, 0, 0, zona).toInstant());
        assertThat(ExportacaoRelatorioService.proxima(null, agora)).isNull();
    }
}
