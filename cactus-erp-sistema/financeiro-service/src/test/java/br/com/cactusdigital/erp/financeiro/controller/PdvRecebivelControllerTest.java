package br.com.cactusdigital.erp.financeiro.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.financeiro.dto.RecebiveisVendaPdvRequest;
import br.com.cactusdigital.erp.financeiro.dto.RecebiveisVendaPdvResponse;
import br.com.cactusdigital.erp.financeiro.service.RecebivelCartaoPdvService;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

class PdvRecebivelControllerTest {

    private final RecebivelCartaoPdvService service = mock(RecebivelCartaoPdvService.class);
    private final PdvRecebivelController controller = new PdvRecebivelController(service);
    private final RecebiveisVendaPdvRequest request = mock(RecebiveisVendaPdvRequest.class);

    @Test
    void entregaConcorrenteBarradaPeloUniqueRepeteEResponderIdempotente() {
        when(service.gerar(any()))
                .thenThrow(new DataIntegrityViolationException("duplicado"))
                .thenReturn(new RecebiveisVendaPdvResponse(0, 3));

        assertThat(controller.gerar(request)).isEqualTo(new RecebiveisVendaPdvResponse(0, 3));
        verify(service, times(2)).gerar(any());
    }

    @Test
    void naoRepeteMaisDeUmaVezSeOConflitoPersistir() {
        when(service.gerar(any())).thenThrow(new DataIntegrityViolationException("duplicado"));

        assertThatThrownBy(() -> controller.gerar(request)).isInstanceOf(DataIntegrityViolationException.class);
        verify(service, times(2)).gerar(any());
    }
}
