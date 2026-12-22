package br.com.cactusdigital.erp.agentes.qualidade;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class NormalizadorDescricaoTest {

    @Test
    void caixaAltaViraTituloComMedidasPadronizadas() {
        assertThat(NormalizadorDescricao.normalizar("CAFE MELITTA 500G")).isEqualTo("Cafe Melitta 500g");
        assertThat(NormalizadorDescricao.normalizar("REFRIG COCA COLA 2l")).isEqualTo("Refrigerante Coca Cola 2L");
        assertThat(NormalizadorDescricao.normalizar("pao de queijo c/ recheio 350ML")).isEqualTo("Pao de Queijo com Recheio 350ml");
    }

    @Test
    void espacosDuplicadosEAbreviacoesSaemPorExtenso() {
        assertThat(NormalizadorDescricao.normalizar("  Biscoito   Choc.  Recheado  ")).isEqualTo("Biscoito Chocolate Recheado");
        assertThat(NormalizadorDescricao.normalizar("Sabonete  CX 12")).isEqualTo("Sabonete Caixa 12");
    }

    @Test
    void caixaMistaERespeitadaEDescricaoCertaNaoMuda() {
        assertThat(NormalizadorDescricao.normalizar("iPhone Capa Azul")).isEqualTo("iPhone Capa Azul");
        assertThat(NormalizadorDescricao.normalizar("Café Melitta 500g")).isEqualTo("Café Melitta 500g");
    }

    @Test
    void siglasContinuamEmMaiuscula() {
        assertThat(NormalizadorDescricao.normalizar("SMART TV LED 43")).isEqualTo("Smart TV LED 43");
    }

    @Test
    void chaveIgnoraAcentoCaixaPontuacaoEEspacoNaMedida() {
        assertThat(NormalizadorDescricao.chave("CAFÉ  Melitta 500 g")).isEqualTo(NormalizadorDescricao.chave("cafe melitta 500G"));
        assertThat(NormalizadorDescricao.chave("Café Melitta 250g")).isNotEqualTo(NormalizadorDescricao.chave("Café Melitta 500g"));
    }

    @Test
    void suspeitaQuandoTemSimboloEstranhoOuPalavraSemVogal() {
        assertThat(NormalizadorDescricao.suspeita("Prsc Fat Kg")).isTrue();
        assertThat(NormalizadorDescricao.suspeita("Cafe ** Melitta #2")).isTrue();
        assertThat(NormalizadorDescricao.suspeita("Smart TV LED 43")).isFalse();
        assertThat(NormalizadorDescricao.suspeita("Café Melitta 500g")).isFalse();
    }
}
