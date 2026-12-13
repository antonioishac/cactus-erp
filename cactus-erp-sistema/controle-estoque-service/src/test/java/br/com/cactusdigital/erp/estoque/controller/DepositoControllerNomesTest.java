package br.com.cactusdigital.erp.estoque.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.estoque.service.DepositoService;
import java.util.List;
import java.util.Map;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;

class DepositoControllerNomesTest {

    private final DepositoService service = mock(DepositoService.class);
    private final DepositoController controller = new DepositoController(service);

    @Test
    void devolveOMapaDoServico() {
        when(service.nomes(List.of(1L, 2L))).thenReturn(Map.of(1L, "Principal", 2L, "Secundário"));

        assertThat(controller.nomes(List.of(1L, 2L))).containsEntry(1L, "Principal").containsEntry(2L, "Secundário");
    }

    @Test
    void limiteDe500IdsPorChamada() {
        List<Long> noLimite = LongStream.rangeClosed(1, 500).boxed().toList();
        List<Long> acima = LongStream.rangeClosed(1, 501).boxed().toList();
        when(service.nomes(noLimite)).thenReturn(Map.of());

        assertThat(controller.nomes(noLimite)).isEmpty();
        assertThatThrownBy(() -> controller.nomes(acima)).isInstanceOf(BusinessException.class);
    }

    @Test
    void exigeEstoqueConsultar() throws Exception {
        assertThat(DepositoController.class.getMethod("nomes", List.class).getAnnotation(PreAuthorize.class).value())
                .isEqualTo("hasAuthority('ESTOQUE_CONSULTAR')");
    }
}
