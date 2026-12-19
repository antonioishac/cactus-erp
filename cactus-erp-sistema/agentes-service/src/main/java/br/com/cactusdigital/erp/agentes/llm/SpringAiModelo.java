package br.com.cactusdigital.erp.agentes.llm;

import br.com.cactusdigital.erp.agentes.entity.PerfilModelo;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.util.MimeType;

/** {@link ModeloLinguagem} sobre um {@link ChatModel} do Spring AI (Ollama ou Anthropic). */
public class SpringAiModelo implements ModeloLinguagem {

    private final PerfilModelo perfil;
    private final ChatClient cliente;
    private final String modeloTexto;
    private final String modeloVisao;

    public SpringAiModelo(PerfilModelo perfil, ChatModel chatModel, String modeloTexto, String modeloVisao) {
        this.perfil = perfil;
        this.cliente = ChatClient.create(chatModel);
        this.modeloTexto = modeloTexto;
        this.modeloVisao = modeloVisao;
    }

    @Override
    public PerfilModelo perfil() {
        return perfil;
    }

    @Override
    public RespostaModelo responder(String sistema, String usuario) {
        ChatResponse resposta = cliente.prompt()
                .options(opcoes(modeloTexto))
                .system(sistema)
                .user(usuario)
                .call()
                .chatResponse();
        return converter(resposta);
    }

    @Override
    public RespostaModelo conversarComFerramentas(String sistema, String usuario, Object ferramentas) {
        ChatResponse resposta = cliente.prompt()
                .options(opcoes(modeloTexto))
                .system(sistema)
                .user(usuario)
                .tools(ferramentas)
                .call()
                .chatResponse();
        return converter(resposta);
    }

    @Override
    public RespostaModelo responderComImagem(String sistema, String usuario, byte[] imagem, String contentType) {
        ChatResponse resposta = cliente.prompt()
                .options(opcoes(modeloVisao))
                .system(sistema)
                .user(u -> u.text(usuario).media(MimeType.valueOf(contentType), new ByteArrayResource(imagem)))
                .call()
                .chatResponse();
        return converter(resposta);
    }

    /** No local, "pensar" antes de responder custa minutos em CPU e não ajuda em tarefa de classificação: desligado. */
    private ChatOptions.Builder<?> opcoes(String modelo) {
        if (perfil == PerfilModelo.LOCAL) {
            return OllamaChatOptions.builder().model(modelo).temperature(0.1).numPredict(1024).disableThinking();
        }
        return ChatOptions.builder().model(modelo).temperature(0.1).maxTokens(1024);
    }

    private static RespostaModelo converter(ChatResponse resposta) {
        if (resposta == null || resposta.getResult() == null || resposta.getResult().getOutput() == null) {
            return new RespostaModelo("", 0, 0);
        }
        String texto = resposta.getResult().getOutput().getText();
        var uso = resposta.getMetadata() != null ? resposta.getMetadata().getUsage() : null;
        long entrada = uso != null && uso.getPromptTokens() != null ? uso.getPromptTokens() : 0;
        long saida = uso != null && uso.getCompletionTokens() != null ? uso.getCompletionTokens() : 0;
        return new RespostaModelo(texto != null ? texto : "", entrada, saida);
    }
}
