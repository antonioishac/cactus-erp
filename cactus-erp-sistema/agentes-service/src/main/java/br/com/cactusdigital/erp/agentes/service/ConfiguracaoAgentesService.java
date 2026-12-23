package br.com.cactusdigital.erp.agentes.service;

import br.com.cactusdigital.erp.agentes.agente.Agente;
import br.com.cactusdigital.erp.agentes.agente.RegistroAgentes;
import br.com.cactusdigital.erp.agentes.config.AgentesProperties;
import br.com.cactusdigital.erp.agentes.dto.AgenteConfigRequest;
import br.com.cactusdigital.erp.agentes.dto.AgenteEmpresaRequest;
import br.com.cactusdigital.erp.agentes.dto.AgenteEmpresaResponse;
import br.com.cactusdigital.erp.agentes.dto.AgenteResponse;
import br.com.cactusdigital.erp.agentes.entity.AgenteConfig;
import br.com.cactusdigital.erp.agentes.entity.AgenteEmpresa;
import br.com.cactusdigital.erp.agentes.entity.PerfilModelo;
import br.com.cactusdigital.erp.agentes.entity.SituacaoProposta;
import br.com.cactusdigital.erp.agentes.repository.AgenteConfigRepository;
import br.com.cactusdigital.erp.agentes.repository.AgenteEmpresaRepository;
import br.com.cactusdigital.erp.agentes.repository.AgentePropostaRepository;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Liga/desliga a IA da empresa e ajusta cada agente. Sem registro, a empresa nasce com a IA DESLIGADA. */
@Service
@RequiredArgsConstructor
public class ConfiguracaoAgentesService {

    static final BigDecimal CONFIANCA_PADRAO = new BigDecimal("0.850");

    private final AgenteEmpresaRepository empresas;
    private final AgenteConfigRepository configs;
    private final AgentePropostaRepository propostas;
    private final RegistroAgentes registro;
    private final AgentesProperties propriedades;
    private final ConsumoService consumo;
    private final CredencialService credenciais;

    @Transactional
    public AgenteEmpresa empresa(Long empresaId) {
        return empresas.findByEmpresaId(empresaId).orElseGet(() -> empresas.save(AgenteEmpresa.builder()
                .empresaId(empresaId).iaHabilitada(false).perfilPadrao(PerfilModelo.LOCAL).build()));
    }

    private boolean nuvemDisponivel(Long empresaId) {
        return propriedades.modelos().nuvem().disponivel() || credenciais.temCredencialAtiva(empresaId);
    }

    @Transactional
    public AgenteEmpresaResponse empresaResponse(Long empresaId) {
        return AgenteEmpresaResponse.de(empresa(empresaId), consumo.tokensNoMes(empresaId), nuvemDisponivel(empresaId));
    }

    @Transactional
    public AgenteEmpresaResponse atualizarEmpresa(Long empresaId, AgenteEmpresaRequest pedido) {
        AgenteEmpresa e = empresa(empresaId);
        e.setIaHabilitada(Boolean.TRUE.equals(pedido.iaHabilitada()));
        e.setPerfilPadrao(pedido.perfilPadrao());
        e.setLimiteMensalTokens(pedido.limiteMensalTokens());
        return AgenteEmpresaResponse.de(empresas.save(e), consumo.tokensNoMes(empresaId), nuvemDisponivel(empresaId));
    }

    /** Ajuste do agente; cria o padrão (desligado, REVISAO) na primeira consulta. */
    @Transactional
    public AgenteConfig config(Long empresaId, Agente agente) {
        return configs.findByEmpresaIdAndAgente(empresaId, agente.codigo()).orElseGet(() -> configs.save(AgenteConfig.builder()
                .empresaId(empresaId).agente(agente.codigo()).ativo(false).politica(agente.politicaInicial())
                .confiancaMinima(CONFIANCA_PADRAO).build()));
    }

    @Transactional
    public AgenteResponse atualizarAgente(Long empresaId, String codigo, AgenteConfigRequest pedido) {
        Agente agente = registro.agente(codigo);
        AgenteConfig c = config(empresaId, agente);
        c.setAtivo(Boolean.TRUE.equals(pedido.ativo()));
        c.setPolitica(pedido.politica());
        c.setConfiancaMinima(pedido.confiancaMinima());
        c.setPerfilModelo(pedido.perfilModelo());
        configs.save(c);
        return resposta(agente, c, contagens(empresaId));
    }

    @Transactional
    public List<AgenteResponse> listar(Long empresaId) {
        Map<String, Map<SituacaoProposta, Long>> contagens = contagens(empresaId);
        return registro.todos().stream()
                .sorted(Comparator.comparing(Agente::nome))
                .map(a -> resposta(a, config(empresaId, a), contagens))
                .toList();
    }

    /** Todas as empresas com IA ligada (base do agendamento). */
    @Transactional(readOnly = true)
    public List<AgenteEmpresa> empresasComIa() {
        return empresas.findByIaHabilitadaTrue();
    }

    @Transactional(readOnly = true)
    public List<AgenteConfig> agentesAtivos(Long empresaId) {
        return configs.findByEmpresaId(empresaId).stream().filter(AgenteConfig::isAtivo).toList();
    }

    private Map<String, Map<SituacaoProposta, Long>> contagens(Long empresaId) {
        Map<String, Map<SituacaoProposta, Long>> mapa = new HashMap<>();
        for (var c : propostas.contagens(empresaId)) {
            mapa.computeIfAbsent(c.getAgente(), k -> new EnumMap<>(SituacaoProposta.class)).put(c.getSituacao(), c.getTotal());
        }
        return mapa;
    }

    private static AgenteResponse resposta(Agente a, AgenteConfig c, Map<String, Map<SituacaoProposta, Long>> contagens) {
        Map<SituacaoProposta, Long> n = contagens.getOrDefault(a.codigo(), Map.of());
        return new AgenteResponse(a.codigo(), a.nome(), a.descricao(), c.isAtivo(), c.getPolitica(), c.getConfiancaMinima(),
                c.getPerfilModelo(), n.getOrDefault(SituacaoProposta.PENDENTE, 0L), n.getOrDefault(SituacaoProposta.APLICADA, 0L),
                n.getOrDefault(SituacaoProposta.REJEITADA, 0L));
    }
}
