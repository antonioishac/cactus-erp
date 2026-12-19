package br.com.cactusdigital.erp.agentes.llm;

import br.com.cactusdigital.erp.agentes.entity.PerfilModelo;

/**
 * Porta para o modelo de linguagem. Os agentes só conhecem isto: trocar Ollama/Anthropic (ou um modelo falso nos
 * testes) não mexe em nenhum agente.
 */
public interface ModeloLinguagem {

    PerfilModelo perfil();

    RespostaModelo responder(String sistema, String usuario);

    /** Conversa em que o modelo pode chamar as ferramentas (métodos {@code @Tool}) do objeto dado, sempre só de leitura. */
    default RespostaModelo conversarComFerramentas(String sistema, String usuario, Object ferramentas) {
        throw new UnsupportedOperationException("Este modelo não oferece chamada de ferramentas");
    }

    /** Pergunta sobre uma imagem (visão). */
    RespostaModelo responderComImagem(String sistema, String usuario, byte[] imagem, String contentType);
}
