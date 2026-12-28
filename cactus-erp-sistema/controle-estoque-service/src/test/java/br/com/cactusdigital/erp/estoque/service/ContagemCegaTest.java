package br.com.cactusdigital.erp.estoque.service;

import static br.com.cactusdigital.erp.estoque.entity.SituacaoInventario.EM_CONTAGEM;
import static br.com.cactusdigital.erp.estoque.entity.SituacaoInventario.FINALIZADO;
import static br.com.cactusdigital.erp.estoque.entity.TipoInventario.CEGA;
import static br.com.cactusdigital.erp.estoque.entity.TipoInventario.POR_SALDO;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

class ContagemCegaTest {

    @AfterEach
    void limpar() {
        SecurityContextHolder.clearContext();
    }

    private void logado(String authority) {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("u", null, authority));
    }

    @Test
    void escondeSoDeQuemNaoGerenciaEnquantoACegaEstaAberta() {
        logado("ESTOQUE_INVENTARIO_CONTAR");
        assertThat(ContagemCega.oculta(CEGA, EM_CONTAGEM)).isTrue();
        assertThat(ContagemCega.oculta(CEGA, FINALIZADO)).isTrue();
        assertThat(ContagemCega.oculta(POR_SALDO, EM_CONTAGEM)).isTrue();
        logado("ESTOQUE_CONSULTAR");
        assertThat(ContagemCega.oculta(CEGA, EM_CONTAGEM)).isTrue();
        assertThat(ContagemCega.oculta(CEGA, FINALIZADO)).isFalse();
        assertThat(ContagemCega.oculta(POR_SALDO, EM_CONTAGEM)).isFalse();
        logado("ESTOQUE_INVENTARIO_GERENCIAR");
        assertThat(ContagemCega.oculta(CEGA, EM_CONTAGEM)).isFalse();
    }
}
