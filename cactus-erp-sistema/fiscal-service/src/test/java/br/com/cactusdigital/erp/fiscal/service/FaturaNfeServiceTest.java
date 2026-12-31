package br.com.cactusdigital.erp.fiscal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.fiscal.client.VendaClient;
import br.com.cactusdigital.erp.fiscal.client.dto.CondicaoPagamentoClienteDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.VendaClienteDTO;
import br.com.cactusdigital.erp.fiscal.entity.DuplicataNfe;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class FaturaNfeServiceTest {

    private final VendaClient vendaClient = mock(VendaClient.class);
    private final FaturaNfeService service = new FaturaNfeService(vendaClient);

    private static VendaClienteDTO venda(Long condicaoId) {
        return new VendaClienteDTO(1L, 1L, 2L, null, null, LocalDate.of(2026, 12, 1), new BigDecimal("10"),
                BigDecimal.ZERO, new BigDecimal("10.000000"), "CONFIRMADA", List.of(), condicaoId);
    }

    private void condicao(Integer... dias) {
        List<CondicaoPagamentoClienteDTO.Parcela> parcelas = java.util.stream.IntStream.range(0, dias.length)
                .mapToObj(i -> new CondicaoPagamentoClienteDTO.Parcela(i + 1, dias[i])).toList();
        when(vendaClient.buscarCondicaoPagamento(4L)).thenReturn(new CondicaoPagamentoClienteDTO(4L, parcelas));
    }

    @Test
    void divideEmCentavosComORestoNaUltimaEVencimentoPelosDias() {
        condicao(30, 60, 90);

        assertThat(service.duplicatas(venda(4L))).containsExactly(
                new DuplicataNfe("001", LocalDate.of(2026, 12, 31), new BigDecimal("3.33")),
                new DuplicataNfe("002", LocalDate.of(2027, 1, 30), new BigDecimal("3.33")),
                new DuplicataNfe("003", LocalDate.of(2027, 3, 1), new BigDecimal("3.34")));
    }

    @Test
    void vendaAVistaOuSemCondicaoNaoTemFatura() {
        condicao(0);

        assertThat(service.duplicatas(venda(4L))).isEmpty();
        assertThat(service.duplicatas(venda(null))).isEmpty();
        assertThat(service.duplicatas(null)).isEmpty();
    }
}
