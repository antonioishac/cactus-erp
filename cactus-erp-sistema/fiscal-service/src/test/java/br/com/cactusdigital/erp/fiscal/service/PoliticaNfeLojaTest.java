package br.com.cactusdigital.erp.fiscal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.fiscal.entity.DocumentoVendaOnline;
import br.com.cactusdigital.erp.fiscal.entity.ModeloVendaOnline;
import br.com.cactusdigital.erp.fiscal.repository.DocumentoVendaOnlineRepository;
import java.util.List;
import org.junit.jupiter.api.Test;

class PoliticaNfeLojaTest {

    private final DocumentoVendaOnlineRepository repository = mock(DocumentoVendaOnlineRepository.class);
    private final PoliticaNfeLoja politica = new PoliticaNfeLoja(repository);

    @Test
    void semPreferencia_internaEmNfceEInterestadualEmNfe() {
        assertThat(politica.modelo(1L, 2L, "SP", "sp")).isEqualTo(ModeloVendaOnline.NFCE);
        assertThat(politica.modelo(1L, 2L, "SP", "RJ")).isEqualTo(ModeloVendaOnline.NFE);
    }

    @Test
    void preferenciaMaisEspecificaVenceENuncaAfetaInterestadual() {
        when(repository.findByEmpresaIdOrderByLojaIdAscUfDestinoAsc(1L)).thenReturn(List.of(
                regra(0L, "", ModeloVendaOnline.NFE), regra(2L, "", ModeloVendaOnline.NFCE),
                regra(2L, "SP", ModeloVendaOnline.NFE), regra(3L, "", ModeloVendaOnline.NFCE)));

        assertThat(politica.modelo(1L, 2L, "SP", "SP")).isEqualTo(ModeloVendaOnline.NFE);
        assertThat(politica.modelo(1L, 3L, "SP", "SP")).isEqualTo(ModeloVendaOnline.NFCE);
        assertThat(politica.modelo(1L, 9L, "SP", "SP")).isEqualTo(ModeloVendaOnline.NFE);
        assertThat(politica.modelo(1L, 3L, "SP", "MG")).isEqualTo(ModeloVendaOnline.NFE);
    }

    private static DocumentoVendaOnline regra(Long loja, String uf, ModeloVendaOnline modelo) {
        return DocumentoVendaOnline.builder().empresaId(1L).lojaId(loja).ufDestino(uf).modelo(modelo).build();
    }
}
