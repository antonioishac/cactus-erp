package br.com.cactuserp.pdv.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class IntervencaoServiceTest {

    @Test
    void classificaOsMotivosDoQuiosque() {
        assertThat(IntervencaoService.classificar("Venda restrita: o atendente precisa conferir a idade.")).isEqualTo("IDADE");
        assertThat(IntervencaoService.classificar("Remover Coca-Cola 2L")).isEqualTo("REMOVER_ITEM");
        assertThat(IntervencaoService.classificar("Cancelar toda a compra")).isEqualTo("CANCELAR_COMPRA");
        assertThat(IntervencaoService.classificar("Sair do autoatendimento e abrir o PDV completo")).isEqualTo("SAIR_MODO");
        assertThat(IntervencaoService.classificar(null)).isEqualTo("OUTRO");
    }
}
