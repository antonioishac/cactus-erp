package br.com.cactusdigital.erp.agentes.preco;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cactusdigital.erp.agentes.entity.PerfilModelo;
import br.com.cactusdigital.erp.agentes.llm.ModeloLinguagem;
import br.com.cactusdigital.erp.agentes.llm.RespostaModelo;
import br.com.cactusdigital.erp.agentes.preco.PrecificadorMargem.Motivo;
import br.com.cactusdigital.erp.agentes.preco.PrecificadorMargem.Sugestao;
import java.math.BigDecimal;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class ComentarioPrecoModeloTest {

    private final ComentarioPrecoModelo comentario = new ComentarioPrecoModelo();

    private static Sugestao sugestao() {
        return new Sugestao(7L, "Café Melitta 500g", Motivo.MARGEM_BAIXA, new BigDecimal("10.00"), new BigDecimal("11.00"),
                new BigDecimal("13.90"), new BigDecimal("0.0909"), new BigDecimal("0.2806"), null, "texto da regra");
    }

    private static ModeloLinguagem modelo(AtomicReference<String> prompt, String resposta) {
        return new ModeloLinguagem() {
            @Override public PerfilModelo perfil() { return PerfilModelo.LOCAL; }
            @Override public RespostaModelo responder(String s, String u) {
                prompt.set(u);
                if (resposta == null) {
                    throw new IllegalStateException("fora do ar");
                }
                return new RespostaModelo(resposta, 30, 10);
            }
            @Override public RespostaModelo responderComImagem(String s, String u, byte[] i, String c) { throw new UnsupportedOperationException(); }
        };
    }

    @Test
    void promptLevaSoTipoEPercentuaisSemNomeNemValores() {
        var prompt = new AtomicReference<String>();

        var texto = comentario.comentar(modelo(prompt, "  Avise o caixa   sobre o aumento. "), sugestao());

        assertThat(texto).contains("Avise o caixa sobre o aumento.");
        assertThat(prompt.get()).contains("MARGEM_BAIXA").contains("26.4%").contains("9.1%").contains("28.1%");
        assertThat(prompt.get()).doesNotContain("Melitta", "Café", "10.00", "11.00", "13.90", "R$");
    }

    @Test
    void falhaOuRespostaVaziaViraSemComentario() {
        assertThat(comentario.comentar(modelo(new AtomicReference<>(), null), sugestao())).isEmpty();
        assertThat(comentario.comentar(modelo(new AtomicReference<>(), "   "), sugestao())).isEmpty();
    }

    @Test
    void comentarioLongoETruncado() {
        var texto = comentario.comentar(modelo(new AtomicReference<>(), "x".repeat(900)), sugestao()).orElseThrow();

        assertThat(texto).hasSize(280);
    }
}
