package br.com.cactusdigital.erp.agentes.qualidade;

import br.com.cactusdigital.erp.agentes.agente.Agente;
import br.com.cactusdigital.erp.agentes.agente.ContextoAgente;
import br.com.cactusdigital.erp.agentes.agente.ResultadoAgente;
import br.com.cactusdigital.erp.agentes.entity.PoliticaAgente;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Cadastro do agente de qualidade de cadastro no catálogo (liga/desliga e perfil de modelo por empresa). O trabalho é
 * sob demanda ({@code QualidadeCadastroService}) e aceitar usa o token de quem decide, por isso a rodada agendada não
 * faz nada aqui. Só propõe: o cadastro só muda quando uma pessoa aceita, e duplicados nunca são mesclados.
 */
@Component
public class AgenteQualidadeCadastro implements Agente {

    public static final String CODIGO = "QUALIDADE_CADASTRO";

    @Override
    public String codigo() {
        return CODIGO;
    }

    @Override
    public String nome() {
        return "Qualidade de cadastro";
    }

    @Override
    public String descricao() {
        return "Acha produtos com NCM ou GTIN inválido, descrição fora do padrão, unidade incoerente, sem categoria ou marca "
                + "e duplicados prováveis, e sugere a correção. Nunca altera o cadastro sozinho e nunca mescla duplicados.";
    }

    @Override
    public PoliticaAgente politicaInicial() {
        return PoliticaAgente.SOMENTE_SUGERIR;
    }

    @Override
    public ResultadoAgente executar(ContextoAgente contexto) {
        return new ResultadoAgente(List.of(), 0, "Sob demanda: gere as sugestões na tela de qualidade de cadastro.");
    }
}
