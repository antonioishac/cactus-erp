package br.com.cactusdigital.erp.vendas.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.vendas.dto.TerminalPdvResponse;
import br.com.cactusdigital.erp.vendas.mapper.VendaPdvMapper;
import br.com.cactusdigital.erp.vendas.repository.VendaPdvDevolucaoRepository;
import br.com.cactusdigital.erp.vendas.repository.VendaPdvRepository;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;

class VendaPdvServiceListagemTest {

    private final VendaPdvRepository repository = mock(VendaPdvRepository.class);
    private final VendaPdvService service = new VendaPdvService(repository, null, null, mock(VendaPdvDevolucaoRepository.class),
            null, mock(VendaPdvMapper.class), mock(org.springframework.context.ApplicationEventPublisher.class));

    VendaPdvServiceListagemTest() {
        ReflectionTestUtils.setField(service, "fusoHorario", "America/Sao_Paulo");
        when(repository.buscarPorPeriodo(any(), any(), any(), any(), any(), any())).thenReturn(Page.empty());
    }

    @Test
    void repassaDispositivoAoRepositorio() {
        service.listar(1L, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 2), 3L, " DISP-A ", PageRequest.of(0, 10));

        verify(repository).buscarPorPeriodo(eq(1L), any(), any(), eq(3L), eq("DISP-A"), any());
    }

    @Test
    void dispositivoEmBrancoViraSemFiltro() {
        service.listar(1L, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 2), null, "  ", PageRequest.of(0, 10));

        verify(repository).buscarPorPeriodo(eq(1L), any(), any(), eq(null), eq(null), any());
    }

    @Test
    void listaTerminaisDaEmpresa() {
        List<TerminalPdvResponse> terminais = List.of(new TerminalPdvResponse("DISP-A", 1L, "Caixa 1"));
        when(repository.listarTerminais(1L)).thenReturn(terminais);

        assertThat(service.listarTerminais(1L)).isEqualTo(terminais);
    }
}
