package br.com.cactusdigital.erp.mobile.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.mobile.entity.PushAssinatura;
import br.com.cactusdigital.erp.mobile.entity.PushPreferencia;
import br.com.cactusdigital.erp.mobile.push.WebPushEnvio;
import br.com.cactusdigital.erp.mobile.repository.AlertaHistoricoRepository;
import br.com.cactusdigital.erp.mobile.repository.PushAssinaturaRepository;
import br.com.cactusdigital.erp.mobile.repository.PushPreferenciaRepository;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class TarefaPushTest {

    private final PushAssinaturaRepository assinaturas = mock(PushAssinaturaRepository.class);
    private final PushPreferenciaRepository preferencias = mock(PushPreferenciaRepository.class);
    private final WebPushEnvio envio = mock(WebPushEnvio.class);
    private final AlertaPushNotificador push = new AlertaPushNotificador(assinaturas, preferencias,
            mock(AlertaHistoricoRepository.class), envio, new ObjectMapper(), ZoneId.of("UTC"));

    private static PushAssinatura aparelho(long usuarioId) {
        return PushAssinatura.builder().empresaId(1L).usuarioId(usuarioId).build();
    }

    @Test
    void avisaSomenteOResponsavel() {
        PushAssinatura dele = aparelho(10);
        PushAssinatura outro = aparelho(11);
        when(assinaturas.findByEmpresaId(1L)).thenReturn(List.of(dele, outro));

        push.notificarTarefa(1L, 10L, Instant.now());

        verify(envio).enviar(org.mockito.ArgumentMatchers.same(dele), any());
        verify(envio, never()).enviar(org.mockito.ArgumentMatchers.same(outro), any());
    }

    @Test
    void respeitaCategoriaDesligada() {
        when(assinaturas.findByEmpresaId(1L)).thenReturn(List.of(aparelho(10)));
        when(preferencias.findByEmpresaIdAndUsuarioId(1L, 10L))
                .thenReturn(Optional.of(PushPreferencia.builder().desligadas("OUTROS").build()));

        push.notificarTarefa(1L, 10L, Instant.now());

        verify(envio, never()).enviar(any(), any());
    }
}
