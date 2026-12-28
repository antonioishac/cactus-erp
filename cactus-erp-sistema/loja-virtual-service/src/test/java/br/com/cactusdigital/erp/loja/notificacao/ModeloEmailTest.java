package br.com.cactusdigital.erp.loja.notificacao;

import static br.com.cactusdigital.erp.loja.entity.EventoNotificacao.PEDIDO_PAGO;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;

class ModeloEmailTest {

    private final Map<String, String> variaveis = Map.of("nome", "Ana\r\nBcc: x@y.com {loja}", "pedido", "#7", "loja", "L");

    @Test
    void vazioUsaPadraoEAssuntoNaoQuebraLinha() {
        assertThat(ModeloEmail.assunto(PEDIDO_PAGO, " ", variaveis)).isEqualTo("Pagamento confirmado — pedido #7");
        assertThat(ModeloEmail.assunto(PEDIDO_PAGO, "Oi {nome}", variaveis)).isEqualTo("Oi Ana Bcc: x@y.com {loja}");
        assertThat(ModeloEmail.paragrafos(PEDIDO_PAGO, "a {pedido}\n\n<b>{loja}</b>", variaveis)).containsExactly("a #7", "<b>L</b>");
    }
}
