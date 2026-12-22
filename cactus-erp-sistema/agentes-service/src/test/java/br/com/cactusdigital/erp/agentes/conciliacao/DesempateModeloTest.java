package br.com.cactusdigital.erp.agentes.conciliacao;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cactusdigital.erp.agentes.entity.PerfilModelo;
import br.com.cactusdigital.erp.agentes.llm.ModeloLinguagem;
import br.com.cactusdigital.erp.agentes.llm.RespostaModelo;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class DesempateModeloTest {

    private final DesempateModelo desempate = new DesempateModelo();
    private final AtomicReference<String> prompt = new AtomicReference<>();

    private ModeloLinguagem modelo(String resposta) {
        return new ModeloLinguagem() {
            @Override public PerfilModelo perfil() { return PerfilModelo.LOCAL; }
            @Override public RespostaModelo responder(String sistema, String usuario) {
                prompt.set(usuario);
                if (resposta == null) {
                    throw new IllegalStateException("fora do ar");
                }
                return new RespostaModelo(resposta, 40, 10);
            }
            @Override public RespostaModelo responderComImagem(String s, String u, byte[] i, String c) { throw new UnsupportedOperationException(); }
        };
    }

    private static CombinadorExtrato.Candidato candidato(String historicoExtrato, String historicoMov) {
        var item = new CombinadorExtrato.ItemExtrato(1L, LocalDate.of(2026, 12, 1), historicoExtrato, new BigDecimal("123456.78"));
        var mov = new CombinadorExtrato.Movimento(2L, true, LocalDate.of(2026, 12, 2), historicoMov, new BigDecimal("123456.78"));
        return new CombinadorExtrato.Candidato(item, mov, new BigDecimal("0.8"), new BigDecimal("0.55"), new BigDecimal("0.2"),
                new BigDecimal("0.05"), 1, false, 0.25);
    }

    @Test
    void escolheBEExplica() {
        var r = desempate.decidir(modelo("Claro: {\"escolha\":\"B\",\"justificativa\":\"data mais próxima\"}"),
                candidato("PIX JOSE DA SILVA CPF 123.456.789-00", "x"), candidato("y", "z"));

        assertThat(r).isPresent();
        assertThat(r.get().alternativa()).isTrue();
        assertThat(r.get().justificativa()).isEqualTo("data mais próxima");
    }

    @Test
    void promptNaoLevaPiiNemValor() {
        desempate.decidir(modelo("{\"escolha\":\"A\",\"justificativa\":\"ok\"}"),
                candidato("PIX JOSE DA SILVA CPF 123.456.789-00", "Recebimento Jose"), candidato("Maria", "Maria"));

        assertThat(prompt.get()).doesNotContain("JOSE", "Jose", "Maria", "123.456", "123456", "CPF");
        assertThat(prompt.get()).contains("Opção A").contains("Opção B");
    }

    @Test
    void respostaInvalidaOuModeloForaDoArNaoDaOpiniao() {
        assertThat(desempate.decidir(modelo("não sei"), candidato("a", "b"), candidato("c", "d"))).isEmpty();
        assertThat(desempate.decidir(modelo("{\"escolha\":\"C\"}"), candidato("a", "b"), candidato("c", "d"))).isEmpty();
        assertThat(desempate.decidir(modelo(null), candidato("a", "b"), candidato("c", "d"))).isEmpty();
    }
}
