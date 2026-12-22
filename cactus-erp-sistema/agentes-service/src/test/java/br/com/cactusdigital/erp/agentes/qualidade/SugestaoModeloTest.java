package br.com.cactusdigital.erp.agentes.qualidade;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cactusdigital.erp.agentes.cliente.ReferenciaCadastro;
import br.com.cactusdigital.erp.agentes.entity.PerfilModelo;
import br.com.cactusdigital.erp.agentes.llm.ModeloLinguagem;
import br.com.cactusdigital.erp.agentes.llm.RespostaModelo;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class SugestaoModeloTest {

    private final SugestaoModelo sugestao = new SugestaoModelo();
    private static final List<ReferenciaCadastro> OPCOES = List.of(new ReferenciaCadastro(1L, "Bebidas", null, null), new ReferenciaCadastro(2L, "Mercearia", null, null));

    private static ModeloLinguagem modelo(AtomicReference<String> prompt, String resposta) {
        return new ModeloLinguagem() {
            @Override public PerfilModelo perfil() { return PerfilModelo.LOCAL; }
            @Override public RespostaModelo responder(String s, String u) {
                prompt.set(u);
                if (resposta == null) {
                    throw new IllegalStateException("fora do ar");
                }
                return new RespostaModelo(resposta, 30, 5);
            }
            @Override public RespostaModelo responderComImagem(String s, String u, byte[] i, String c) { throw new UnsupportedOperationException(); }
        };
    }

    @Test
    void escolheSoEntreAsOpcoesEPromptNaoLevaDadoDeIdentificacao() {
        var prompt = new AtomicReference<String>();

        var escolha = sugestao.escolher(modelo(prompt, " 2. "), "categoria", "Suco de Uva 1L", OPCOES);

        assertThat(escolha).get().extracting(ReferenciaCadastro::nome).isEqualTo("Mercearia");
        assertThat(prompt.get()).contains("Suco de Uva 1L", "1. Bebidas", "2. Mercearia");
        assertThat(prompt.get()).doesNotContain("7891", "id=", "R$");
    }

    @Test
    void respostaForaDaListaZeroOuLixoViraSemSugestao() {
        assertThat(sugestao.escolher(modelo(new AtomicReference<>(), "7"), "marca", "X", OPCOES)).isEmpty();
        assertThat(sugestao.escolher(modelo(new AtomicReference<>(), "0"), "marca", "X", OPCOES)).isEmpty();
        assertThat(sugestao.escolher(modelo(new AtomicReference<>(), "não sei"), "marca", "X", OPCOES)).isEmpty();
        assertThat(sugestao.escolher(modelo(new AtomicReference<>(), null), "marca", "X", OPCOES)).isEmpty();
        assertThat(sugestao.escolher(modelo(new AtomicReference<>(), "1"), "marca", "X", List.of())).isEmpty();
    }

    @Test
    void descricaoLimpaPrecisaPreservarOsNumerosECaberNoCadastro() {
        assertThat(sugestao.limparDescricao(modelo(new AtomicReference<>(), "\"Presunto Fatiado 200g\""), "Prsc Fat 200g")).contains("Presunto Fatiado 200g");
        assertThat(sugestao.limparDescricao(modelo(new AtomicReference<>(), "Presunto Fatiado 100g"), "Prsc Fat 200g")).isEmpty();
        assertThat(sugestao.limparDescricao(modelo(new AtomicReference<>(), "x".repeat(200)), "Prsc Fat 200g")).isEmpty();
        assertThat(sugestao.limparDescricao(modelo(new AtomicReference<>(), "Prsc Fat 200g"), "Prsc Fat 200g")).isEmpty();
        assertThat(sugestao.limparDescricao(modelo(new AtomicReference<>(), null), "Prsc Fat 200g")).isEmpty();
    }
}
