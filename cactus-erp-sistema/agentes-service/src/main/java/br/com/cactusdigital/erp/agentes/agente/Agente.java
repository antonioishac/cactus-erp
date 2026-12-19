package br.com.cactusdigital.erp.agentes.agente;

import br.com.cactusdigital.erp.agentes.entity.PoliticaAgente;

/** Um agente: objetivo próprio, ferramentas permitidas e orçamento. Só produz propostas, nunca altera o ERP. */
public interface Agente {

    /** Código estável (chave em agente_config / agente_proposta). */
    String codigo();

    String nome();

    String descricao();

    /** Política com que o agente nasce numa empresa nova. */
    default PoliticaAgente politicaInicial() {
        return PoliticaAgente.REVISAO;
    }

    /** Executa uma rodada e devolve o que encontrou. */
    ResultadoAgente executar(ContextoAgente contexto);
}
