package br.com.cactusdigital.erp.agentes.llm;

import br.com.cactusdigital.erp.agentes.entity.PerfilModelo;

/**
 * Porta para o modelo de linguagem. Os agentes só conhecem isto: trocar Ollama/Anthropic (ou um modelo falso nos
 * testes) não mexe em nenhum agente.
 */
public interface ModeloLinguagem {

    PerfilModelo perfil();

    RespostaModelo responder(String sistema, String usuario);

    /** Pergunta sobre uma imagem (visão). */
    RespostaModelo responderComImagem(String sistema, String usuario, byte[] imagem, String contentType);
}
