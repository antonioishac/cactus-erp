package br.com.cactusdigital.erp.agentes.imagem;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class AvaliadorImagemTest {

    @Test
    void entendeJsonCercadoDeTextoECercaDeCodigo() {
        var a = AvaliadorImagem.interpretar("Claro!\n```json\n{\"corresponde\": true, \"confianca\": 0.93, \"problemas\": [], \"motivo\": \"mesma marca\"}\n```");
        assertThat(a.corresponde()).isTrue();
        assertThat(a.confianca()).isEqualByComparingTo("0.93");
        assertThat(a.avaliadaPeloModelo()).isTrue();
    }

    @Test
    void problemaApontadoTiraAFotoDaAutomacao() {
        var a = AvaliadorImagem.interpretar("{\"corresponde\": true, \"confianca\": 0.97, \"problemas\": [\"marca_dagua\"], \"motivo\": \"tem marca d'água\"}");
        assertThat(a.confianca()).isLessThanOrEqualTo(new BigDecimal("0.600"));
    }

    @Test
    void naoCorrespondeNuncaPassaDeTrintaPorCento() {
        var a = AvaliadorImagem.interpretar("{\"corresponde\": false, \"confianca\": 0.99, \"problemas\": [], \"motivo\": \"outra marca\"}");
        assertThat(a.corresponde()).isFalse();
        assertThat(a.confianca()).isLessThanOrEqualTo(new BigDecimal("0.300"));
    }

    @Test
    void respostaSemJsonValidoNaoAprovaPorOmissao() {
        for (String ruim : new String[] {"Sim, é o produto!", "", null, "{quebrado", "[1,2]"}) {
            var a = AvaliadorImagem.interpretar(ruim);
            assertThat(a.corresponde()).isFalse();
            assertThat(a.confianca()).isEqualByComparingTo("0");
            assertThat(a.avaliadaPeloModelo()).isFalse();
        }
    }

    @Test
    void confiancaForaDaFaixaEAjustada() {
        var a = AvaliadorImagem.interpretar("{\"corresponde\": true, \"confianca\": 7, \"problemas\": []}");
        assertThat(a.confianca()).isLessThanOrEqualTo(BigDecimal.ONE);
    }

    @Test
    void achadaPorGtinAMarcaDoCadastroNaoReprovaAFoto() {
        var porGtin = new CandidataImagem("OPEN_FOOD_FACTS", "CC-BY-SA", "https://x/a.jpg", "Guarana 2L", "Antarctica", "https://x", true);
        var porNome = new CandidataImagem("OPEN_FOOD_FACTS", "CC-BY-SA", "https://x/a.jpg", "Guarana 2L", "Antarctica", "https://x", false);

        org.assertj.core.api.Assertions.assertThat(AvaliadorImagem.regra(porGtin)).contains("CÓDIGO DE BARRAS").contains("NÃO é problema");
        org.assertj.core.api.Assertions.assertThat(AvaliadorImagem.regra(porNome)).contains("marca e o tipo");
    }

    @Test
    void marcaDiferenteNaoDerrubaAFotoQuandoOGtinConfirmou() {
        String json = "{\"corresponde\":true,\"confianca\":0.95,\"problemas\":[\"marca_diferente\"],\"motivo\":\"mesmo tipo\"}";

        org.assertj.core.api.Assertions.assertThat(AvaliadorImagem.interpretar(json, true).confianca()).isEqualByComparingTo("0.95");
        org.assertj.core.api.Assertions.assertThat(AvaliadorImagem.interpretar(json, false).confianca()).isEqualByComparingTo("0.6");
    }
}
