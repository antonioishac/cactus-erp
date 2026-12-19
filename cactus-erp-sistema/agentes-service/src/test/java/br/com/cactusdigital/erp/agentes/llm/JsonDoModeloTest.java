package br.com.cactusdigital.erp.agentes.llm;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class JsonDoModeloTest {

    @Test
    void extraiOPrimeiroObjetoDeUmaRespostaConversada() {
        var no = JsonDoModelo.extrair("Aqui está: {\"a\": 1, \"b\": {\"c\": 2}} espero ter ajudado").orElseThrow();
        assertThat(no.path("b").path("c").asInt()).isEqualTo(2);
    }

    @Test
    void devolveVazioQuandoNaoHaObjetoValido() {
        assertThat(JsonDoModelo.extrair(null)).isEmpty();
        assertThat(JsonDoModelo.extrair("sem json")).isEmpty();
        assertThat(JsonDoModelo.extrair("{nao e json}")).isEmpty();
    }
}
