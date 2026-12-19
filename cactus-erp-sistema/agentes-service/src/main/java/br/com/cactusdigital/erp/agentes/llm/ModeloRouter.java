package br.com.cactusdigital.erp.agentes.llm;

import br.com.cactusdigital.erp.agentes.config.AgentesProperties;
import br.com.cactusdigital.erp.agentes.entity.PerfilModelo;
import br.com.cactusdigital.erp.agentes.exception.AgentesErrorCode;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import org.springframework.ai.anthropic.AnthropicChatModel;
import org.springframework.ai.anthropic.AnthropicChatOptions;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Escolhe o modelo pelo perfil da empresa/agente. LOCAL = Ollama (o dado não sai da infraestrutura); NUVEM = Anthropic,
 * só quando há chave. Sem nenhum dos dois o serviço sobe normalmente e a execução responde "modelo indisponível".
 */
@Component
public class ModeloRouter {

    private final ObjectProvider<OllamaChatModel> ollama;
    private final AgentesProperties propriedades;
    private final String modeloLocal;

    private volatile ModeloLinguagem local;
    private volatile ModeloLinguagem nuvem;

    public ModeloRouter(ObjectProvider<OllamaChatModel> ollama, AgentesProperties propriedades,
            @Value("${spring.ai.ollama.chat.options.model}") String modeloLocal) {
        this.ollama = ollama;
        this.propriedades = propriedades;
        this.modeloLocal = modeloLocal;
    }

    public ModeloLinguagem para(PerfilModelo perfil) {
        return perfil == PerfilModelo.NUVEM ? nuvem() : local();
    }

    private ModeloLinguagem local() {
        if (local == null) {
            OllamaChatModel modelo = ollama.getIfAvailable();
            if (modelo == null) {
                throw new BusinessException(AgentesErrorCode.MODELO_INDISPONIVEL);
            }
            local = new SpringAiModelo(PerfilModelo.LOCAL, modelo, modeloLocal, propriedades.modelos().localVisao());
        }
        return local;
    }

    private ModeloLinguagem nuvem() {
        if (nuvem == null) {
            AgentesProperties.Nuvem config = propriedades.modelos().nuvem();
            if (config == null || !config.disponivel()) {
                throw new BusinessException(AgentesErrorCode.MODELO_INDISPONIVEL,
                        "Perfil NUVEM sem chave configurada (CACTUS_AGENTES_ANTHROPIC_API_KEY)");
            }
            AnthropicChatModel modelo = AnthropicChatModel.builder()
                    .options(AnthropicChatOptions.builder().apiKey(config.apiKey()).model(config.modelo()).maxTokens(1024).build())
                    .build();
            nuvem = new SpringAiModelo(PerfilModelo.NUVEM, modelo, config.modelo(), config.modelo());
        }
        return nuvem;
    }
}
