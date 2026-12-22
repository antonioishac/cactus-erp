package br.com.cactusdigital.erp.loja.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.loja.gateway.GatewayPagamento;
import br.com.cactusdigital.erp.loja.gateway.GatewaysPagamento;
import br.com.cactusdigital.erp.loja.gateway.WebhookRequest;
import br.com.cactusdigital.erp.loja.repository.WebhookPagamentoRepository;
import java.util.Map;
import org.junit.jupiter.api.Test;

class WebhookPagamentoServiceTest {

    GatewaysPagamento gateways = mock(GatewaysPagamento.class);
    GatewayPagamento gateway = mock(GatewayPagamento.class);
    WebhookRegistroService registro = mock(WebhookRegistroService.class);
    WebhookPagamentoService service = new WebhookPagamentoService(gateways, registro, mock(ConciliacaoPagamentoService.class),
            mock(WebhookPagamentoRepository.class), 64);

    WebhookPagamentoServiceTest() {
        when(gateways.por("SIMULADOR")).thenReturn(gateway);
        when(gateway.nome()).thenReturn("SIMULADOR");
    }

    @Test
    void assinaturaInvalidaNaoGravaNada() {
        when(gateway.assinaturaValida(any())).thenReturn(false);
        assertThatThrownBy(() -> service.receber("SIMULADOR", new WebhookRequest("{}", Map.of(), Map.of()))).isInstanceOf(BusinessException.class);
        verify(registro, never()).registrar(anyString(), any(), anyBoolean());
    }

    @Test
    void corpoAcimaDoLimiteNaoGravaNemConfereAssinatura() {
        String grande = "x".repeat(65);
        assertThatThrownBy(() -> service.receber("SIMULADOR", new WebhookRequest(grande, Map.of(), Map.of()))).isInstanceOf(BusinessException.class);
        verify(registro, never()).registrar(anyString(), any(), anyBoolean());
        verify(gateway, never()).assinaturaValida(any());
    }
}
