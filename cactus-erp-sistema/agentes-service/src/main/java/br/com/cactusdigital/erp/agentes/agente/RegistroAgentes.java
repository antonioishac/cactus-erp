package br.com.cactusdigital.erp.agentes.agente;

import br.com.cactusdigital.erp.agentes.exception.AgentesErrorCode;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** Catálogo dos agentes e dos aplicadores de proposta disponíveis (descoberta por injeção). */
@Component
public class RegistroAgentes {

    private final Map<String, Agente> agentes;
    private final Map<String, AplicadorProposta> aplicadores;

    public RegistroAgentes(List<Agente> agentes, List<AplicadorProposta> aplicadores) {
        this.agentes = agentes.stream().collect(Collectors.toMap(Agente::codigo, Function.identity()));
        this.aplicadores = aplicadores.stream().collect(Collectors.toMap(AplicadorProposta::tipo, Function.identity()));
    }

    public Collection<Agente> todos() {
        return agentes.values();
    }

    public Agente agente(String codigo) {
        Agente agente = agentes.get(codigo);
        if (agente == null) {
            throw new BusinessException(AgentesErrorCode.AGENTE_DESCONHECIDO);
        }
        return agente;
    }

    public AplicadorProposta aplicador(String tipo) {
        AplicadorProposta aplicador = aplicadores.get(tipo);
        if (aplicador == null) {
            throw new BusinessException(AgentesErrorCode.AGENTE_DESCONHECIDO, "Sem aplicador para o tipo " + tipo);
        }
        return aplicador;
    }
}
