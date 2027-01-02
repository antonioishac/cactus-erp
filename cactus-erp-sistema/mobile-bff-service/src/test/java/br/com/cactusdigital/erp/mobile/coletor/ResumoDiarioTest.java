package br.com.cactusdigital.erp.mobile.coletor;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.mobile.repository.PushAssinaturaRepository;
import br.com.cactusdigital.erp.mobile.service.AlertaPushNotificador;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.Test;

class ResumoDiarioTest {

    @Test
    void citaSoOsBlocosComDadoENaoAvisaEmpresaSemNada() {
        var fontes = mock(FontesErp.class);
        var assinaturas = mock(PushAssinaturaRepository.class);
        var notificador = mock(AlertaPushNotificador.class);
        when(assinaturas.empresas()).thenReturn(List.of(1L, 2L));
        when(fontes.vendasNoDia(anyLong(), any())).thenThrow(new IllegalStateException("BI fora"));
        when(fontes.reposicao(1L)).thenReturn(List.of(new FontesErp.Reposicao(3L, "Café", "REPOR_AGORA", BigDecimal.ZERO)));
        when(fontes.saldosNegativos(1L)).thenReturn(2);
        when(fontes.lotesVencendo(1L, 7)).thenReturn(List.of(
                new FontesErp.Lote(11L, "L1", "Iogurte", 2L, "Loja", LocalDate.now(), 0)));

        new ResumoDiario(fontes, assinaturas, notificador, ZoneId.of("America/Sao_Paulo")).enviar();

        verify(notificador).avisarResumo(1L, "Para conferir: rupturas, produtos vencendo, divergências de estoque.");
        verifyNoMoreInteractions(notificador);
    }
}
