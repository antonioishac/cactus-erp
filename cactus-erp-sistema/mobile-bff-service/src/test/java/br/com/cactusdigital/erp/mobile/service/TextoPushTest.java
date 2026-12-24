package br.com.cactusdigital.erp.mobile.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TextoPushTest {

    @Test
    void textoDoPushEhGenericoPorTipo() {
        assertThat(AlertaPushNotificador.textoPublico("pagar-vencidos")).isEqualTo("Há conta a pagar vencida");
        assertThat(AlertaPushNotificador.textoPublico("qualquer")).isEqualTo("Abra o sistema para ver");
    }
}
