package br.com.cactusdigital.erp.seguranca.config;

import br.com.cactusdigital.erp.common.security.ResourceServerSupport;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class OrigensWebTest {

    @Test
    void semConfigurarValeODesenvolvimento() {
        assertThat(ResourceServerSupport.origens(" ")).containsExactly("http://localhost:5173", "http://127.0.0.1:5173");
    }

    @Test
    void aceitaListaEIgnoraBarraNoFim() {
        assertThat(ResourceServerSupport.origens("https://erp.loja.com.br/, https://outro.com.br ,"))
                .containsExactly("https://erp.loja.com.br", "https://outro.com.br");
    }
}
