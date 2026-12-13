package br.com.cactusdigital.erp.ged.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cactusdigital.erp.ged.entity.PastaDocumento;
import br.com.cactusdigital.erp.ged.entity.TipoDocumento;
import br.com.cactusdigital.erp.ged.repository.PastaDocumentoRepository;
import br.com.cactusdigital.erp.ged.repository.TipoDocumentoRepository;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

class RelatorioDocumentoNomesServiceTest {

    @Test
    void resolveNomesLocaisDePastaETipo() {
        PastaDocumentoRepository pastas = Mockito.mock(PastaDocumentoRepository.class);
        TipoDocumentoRepository tipos = Mockito.mock(TipoDocumentoRepository.class);
        PastaDocumento p = new PastaDocumento();
        p.setId(3L);
        p.setNome("Contratos");
        TipoDocumento t = new TipoDocumento();
        t.setId(5L);
        t.setNome("Nota Fiscal");
        Mockito.when(pastas.findAllById(Mockito.anyCollection())).thenReturn(List.of(p));
        Mockito.when(tipos.findAllById(Mockito.anyCollection())).thenReturn(List.of(t));

        RelatorioDocumentoNomesService service = new RelatorioDocumentoNomesService(pastas, tipos);
        assertThat(service.nomePasta(3L)).isEqualTo("Contratos");
        assertThat(service.nomeTipo(5L)).isEqualTo("Nota Fiscal");
    }

    @Test
    void caiParaIdQuandoNaoAchaOuRepositorioFalha() {
        PastaDocumentoRepository pastas = Mockito.mock(PastaDocumentoRepository.class);
        TipoDocumentoRepository tipos = Mockito.mock(TipoDocumentoRepository.class);
        Mockito.when(pastas.findAllById(Mockito.anyCollection())).thenReturn(List.of());
        Mockito.when(tipos.findAllById(Mockito.anyCollection())).thenThrow(new IllegalStateException("banco fora"));

        RelatorioDocumentoNomesService service = new RelatorioDocumentoNomesService(pastas, tipos);
        assertThat(service.nomePasta(3L)).isEqualTo("#3");
        assertThat(service.nomeTipo(5L)).isEqualTo("#5");
    }
}
