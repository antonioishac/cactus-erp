package br.com.cactusdigital.erp.fiscal.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.fiscal.dto.ConsultaDfeResponse;
import br.com.cactusdigital.erp.fiscal.entity.AmbienteFiscal;
import br.com.cactusdigital.erp.fiscal.entity.DfeControleNsu;
import br.com.cactusdigital.erp.fiscal.repository.DfeControleNsuRepository;
import br.com.cactusdigital.erp.fiscal.sefaz.DfeProperties;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

class DfeAgendamentoTest {

    private static final Instant AGORA = Instant.parse("2026-12-23T12:00:00Z");

    private final DfeControleNsuRepository repository = mock(DfeControleNsuRepository.class);
    private final DistribuicaoDfeService service = mock(DistribuicaoDfeService.class);
    private final ConsultaDfeResponse resposta = new ConsultaDfeResponse("137", "m", 1, 0, 0, "0", "0", null);
    private final DfeAgendamento job = new DfeAgendamento(repository, service, new DfeProperties(null, null, null, null), Clock.fixed(AGORA, ZoneOffset.UTC));

    @org.junit.jupiter.api.BeforeEach
    void preparar() {
        when(service.consultarNovos(org.mockito.ArgumentMatchers.anyLong())).thenReturn(resposta);
    }

    @Test
    void jobSoExisteQuandoHabilitadoExplicitamente() {
        ConditionalOnProperty condicao = DfeAgendamento.class.getAnnotation(ConditionalOnProperty.class);

        org.assertj.core.api.Assertions.assertThat(condicao.havingValue()).isEqualTo("true");
        org.assertj.core.api.Assertions.assertThat(condicao.matchIfMissing()).isFalse();
    }

    @Test
    void pulaEmpresaDentroDoIntervaloEConsultaAsDemais() {
        var bloqueada = controle(1L, AGORA.plusSeconds(600));
        var livre = controle(2L, AGORA.minusSeconds(1));
        when(repository.findByAgendamentoAtivoTrueOrderByIdAsc()).thenReturn(List.of(bloqueada, livre));

        job.rodar();

        verify(service, never()).consultarNovos(1L);
        verify(service).consultarNovos(2L);
    }

    @Test
    void falhaEmUmaEmpresaNaoImpedeAsOutrasENaoRepete() {
        when(repository.findByAgendamentoAtivoTrueOrderByIdAsc()).thenReturn(List.of(controle(1L, null), controle(2L, null)));
        when(service.consultarNovos(1L)).thenThrow(new IllegalStateException("falhou"));

        job.rodar();

        verify(service, org.mockito.Mockito.times(1)).consultarNovos(1L);
        verify(service).consultarNovos(2L);
    }

    private static DfeControleNsu controle(Long empresaId, Instant proxima) {
        return DfeControleNsu.builder().empresaId(empresaId).ambiente(AmbienteFiscal.HOMOLOGACAO).agendamentoAtivo(true).proximaConsultaApos(proxima).build();
    }
}
