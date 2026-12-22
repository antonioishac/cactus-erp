package br.com.cactusdigital.erp.agentes.conciliacao;

import br.com.cactusdigital.erp.agentes.agente.Agente;
import br.com.cactusdigital.erp.agentes.agente.ContextoAgente;
import br.com.cactusdigital.erp.agentes.agente.ResultadoAgente;
import br.com.cactusdigital.erp.agentes.entity.PoliticaAgente;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Cadastro do agente de conciliação assistida no catálogo (liga/desliga e perfil de modelo por empresa, como os demais).
 * O trabalho é por conta bancária e sob demanda (precisa do token de quem opera o financeiro), feito por
 * {@code ConciliacaoAssistidaService}; por isso a rodada agendada não faz nada aqui. Só propõe: aceitar é humano.
 */
@Component
public class AgenteConciliacao implements Agente {

    public static final String CODIGO = "CONCILIACAO_BANCARIA";

    @Override
    public String codigo() {
        return CODIGO;
    }

    @Override
    public String nome() {
        return "Conciliação bancária";
    }

    @Override
    public String descricao() {
        return "Sugere os pares extrato × lançamento que a conciliação automática deixou pendentes (valor, data e descrição), com "
                + "pontuação e justificativa. Nunca concilia sozinho: você aceita ou rejeita cada sugestão.";
    }

    @Override
    public PoliticaAgente politicaInicial() {
        return PoliticaAgente.SOMENTE_SUGERIR;
    }

    @Override
    public ResultadoAgente executar(ContextoAgente contexto) {
        return new ResultadoAgente(List.of(), 0, "Sob demanda: gere as sugestões na tela de conciliação bancária.");
    }
}
