package br.com.cactusdigital.erp.estoque.service;

import static br.com.cactusdigital.erp.estoque.service.SugestaoEncalhe.Acao.*;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SugestaoEncalheTest {

    @Test
    void vencimento() {
        assertThat(SugestaoEncalhe.vencimento(-1, 0, true).acao()).isEqualTo(DEVOLUCAO);
        assertThat(SugestaoEncalhe.vencimento(20, 10, true).acao()).isEqualTo(ACOMPANHAR);
        assertThat(SugestaoEncalhe.vencimento(20, null, true).acao()).isEqualTo(TRANSFERENCIA);
        assertThat(SugestaoEncalhe.vencimento(60, null, false).acao()).isEqualTo(DEVOLUCAO);
        assertThat(SugestaoEncalhe.vencimento(20, 40, false).acao()).isEqualTo(PROMOCAO);
    }

    @Test
    void parado() {
        assertThat(SugestaoEncalhe.parado(null, false).acao()).isEqualTo(DEVOLUCAO);
        assertThat(SugestaoEncalhe.parado(90L, false).acao()).isEqualTo(PROMOCAO);
        assertThat(SugestaoEncalhe.parado(200L, true).acao()).isEqualTo(TRANSFERENCIA);
    }
}
