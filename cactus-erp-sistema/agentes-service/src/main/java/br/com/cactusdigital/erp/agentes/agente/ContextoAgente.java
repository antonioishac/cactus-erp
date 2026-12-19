package br.com.cactusdigital.erp.agentes.agente;

import br.com.cactusdigital.erp.agentes.entity.AgenteConfig;
import br.com.cactusdigital.erp.agentes.llm.ModeloLinguagem;

/** O que o agente recebe para rodar: empresa, ajuste e o modelo já escolhido (com contagem de tokens). */
public record ContextoAgente(Long empresaId, AgenteConfig config, ModeloLinguagem modelo) {
}
