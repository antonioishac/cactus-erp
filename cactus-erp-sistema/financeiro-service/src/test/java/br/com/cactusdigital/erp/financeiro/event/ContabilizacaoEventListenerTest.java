package br.com.cactusdigital.erp.financeiro.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.doThrow;

import br.com.cactusdigital.erp.financeiro.client.ContabilidadeClient;
import br.com.cactusdigital.erp.financeiro.client.EstornarEventoClientRequest;
import br.com.cactusdigital.erp.financeiro.client.ContabilizarEventoClientRequest;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.client.RestClient;

class ContabilizacaoEventListenerTest {

    private final ContabilidadeClient client = mock(ContabilidadeClient.class);
    private final ContabilizacaoEventListener listener = new ContabilizacaoEventListener(client);

    private ContabilizacaoSolicitadaEvent evento() {
        return new ContabilizacaoSolicitadaEvent(7L, "CONTA_RECEBER_BAIXADA", 55L,
                new BigDecimal("123.45"), LocalDate.of(2026, 12, 1), "NF-9");
    }

    @Test
    void disparaEventoComOrigemEValorCorretos() {
        listener.aoSolicitar(evento());

        ArgumentCaptor<ContabilizarEventoClientRequest> captor = ArgumentCaptor.forClass(ContabilizarEventoClientRequest.class);
        verify(client, org.mockito.Mockito.timeout(2000)).contabilizar(captor.capture());
        assertThat(captor.getValue().empresaId()).isEqualTo(7L);
        assertThat(captor.getValue().evento()).isEqualTo("CONTA_RECEBER_BAIXADA");
        assertThat(captor.getValue().origemId()).isEqualTo(55L);
        assertThat(captor.getValue().valor()).isEqualByComparingTo("123.45");
    }

    @Test
    void falhaDoClientNaoPropaga() {
        doThrow(new IllegalStateException("fora do ar")).when(client).contabilizar(any());

        listener.aoSolicitar(evento());
    }

    @Test
    void clientEngoleErroDeTransporte() {
        RestClient restClient = RestClient.builder().baseUrl("http://localhost:1").build();
        new ContabilidadeClient(restClient).contabilizar(new ContabilizarEventoClientRequest(
                1L, "VENDA_FATURADA", 1L, BigDecimal.ONE, LocalDate.now(), null));
    }

    @Test
    void disparaEstornoComEventoOrigemEMotivo() {
        listener.aoSolicitarEstorno(new EstornoContabilSolicitadoEvent(7L, "CONTA_RECEBER_BAIXADA", 55L, "Baixa estornada"));

        verify(client, org.mockito.Mockito.timeout(2000)).estornar(new EstornarEventoClientRequest(7L, "CONTA_RECEBER_BAIXADA", 55L, "Baixa estornada"));
    }

    @Test
    void falhaNoEstornoNaoPropaga() {
        doThrow(new IllegalStateException("fora do ar")).when(client).estornar(any());

        listener.aoSolicitarEstorno(new EstornoContabilSolicitadoEvent(7L, "CONTA_RECEBER_BAIXADA", 55L, "x"));
    }

    @Test
    void clientEngoleErroDeTransporteNoEstorno() {
        RestClient restClient = RestClient.builder().baseUrl("http://localhost:1").build();
        new ContabilidadeClient(restClient).estornar(new EstornarEventoClientRequest(1L, "VENDA_FATURADA", 1L, "x"));
    }
}
