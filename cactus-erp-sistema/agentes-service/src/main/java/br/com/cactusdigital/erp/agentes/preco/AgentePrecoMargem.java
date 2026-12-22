package br.com.cactusdigital.erp.agentes.preco;

import br.com.cactusdigital.erp.agentes.agente.Agente;
import br.com.cactusdigital.erp.agentes.agente.ContextoAgente;
import br.com.cactusdigital.erp.agentes.agente.ResultadoAgente;
import br.com.cactusdigital.erp.agentes.entity.PoliticaAgente;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Cadastro do agente de preço e margem no catálogo (liga/desliga e perfil de modelo por empresa). O trabalho é sob
 * demanda ({@code PrecoMargemService}) e aceitar usa o token de quem decide, por isso a rodada agendada não faz nada
 * aqui. Só propõe: o preço só muda quando uma pessoa aceita.
 */
@Component
public class AgentePrecoMargem implements Agente {

    public static final String CODIGO = "PRECO_MARGEM";

    @Override
    public String codigo() {
        return CODIGO;
    }

    @Override
    public String nome() {
        return "Preço e margem";
    }

    @Override
    public String descricao() {
        return "Sugere reajuste quando a margem fica abaixo do mínimo ou o custo da última compra subiu, e promoção para "
                + "estoque parado, sempre com preço sugerido, margem resultante e justificativa. Nunca altera o preço sozinho.";
    }

    @Override
    public PoliticaAgente politicaInicial() {
        return PoliticaAgente.SOMENTE_SUGERIR;
    }

    @Override
    public ResultadoAgente executar(ContextoAgente contexto) {
        return new ResultadoAgente(List.of(), 0, "Sob demanda: gere as sugestões na tela de preço e margem.");
    }
}
