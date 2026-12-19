package br.com.cactusdigital.erp.agentes.agente;

import br.com.cactusdigital.erp.agentes.entity.AgenteProposta;

/** Executa (e desfaz) uma proposta de um tipo no serviço de destino, sempre pelas APIs existentes. */
public interface AplicadorProposta {

    String tipo();

    /** @param anexo conteúdo guardado com a proposta (pode ser nulo) */
    void aplicar(AgenteProposta proposta, byte[] anexo, String contentType);

    void reverter(AgenteProposta proposta);
}
