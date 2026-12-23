package br.com.cactusdigital.erp.agentes.byok;

import br.com.cactusdigital.erp.agentes.entity.PerfilModelo;
import br.com.cactusdigital.erp.agentes.llm.ModeloLinguagem;
import br.com.cactusdigital.erp.agentes.llm.OpenAiCompativelModelo;
import br.com.cactusdigital.erp.agentes.llm.SpringAiModelo;
import br.com.cactusdigital.erp.common.net.HttpsFixoNoIp;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.anthropic.AnthropicChatModel;
import org.springframework.ai.anthropic.AnthropicChatOptions;
import org.springframework.stereotype.Component;

/** Monta o modelo de linguagem de uma credencial da empresa (Anthropic ou OpenAI-compatível). Não guarda a chave. */
@Component
@RequiredArgsConstructor
public class FabricaModeloByok {

    private final ValidadorUrlProvedor validador;

    public ModeloLinguagem criar(DadosCredencial dados) {
        return criar(dados, 1024);
    }

    /** {@code maxTokens} pequeno serve ao teste de conexão (custo mínimo). */
    public ModeloLinguagem criar(DadosCredencial dados, int maxTokens) {
        return switch (dados.provedor()) {
            case ANTHROPIC -> {
                AnthropicChatModel chat = AnthropicChatModel.builder()
                        .options(AnthropicChatOptions.builder().apiKey(dados.chave()).model(dados.modelo()).maxTokens(maxTokens).build())
                        .build();
                yield new SpringAiModelo(PerfilModelo.NUVEM, chat, dados.modelo(), dados.modelo());
            }
            case OPENAI_COMPATIVEL -> new OpenAiCompativelModelo(validador, HttpsFixoNoIp.tls(), dados.urlBase(),
                    dados.chave(), dados.modelo(), maxTokens);
        };
    }
}
