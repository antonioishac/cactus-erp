package br.com.cactusdigital.erp.mobile.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.mobile.config.EscopoUsuario;
import br.com.cactusdigital.erp.mobile.dto.AlertaHistoricoResponse;
import br.com.cactusdigital.erp.mobile.dto.SincronizacaoResultado;
import br.com.cactusdigital.erp.mobile.dto.SincronizarAlertasRequest;
import br.com.cactusdigital.erp.mobile.entity.AlertaHistorico;
import br.com.cactusdigital.erp.mobile.entity.AlertaLeitura;
import br.com.cactusdigital.erp.mobile.exception.MobileErrorCode;
import br.com.cactusdigital.erp.mobile.repository.AlertaHistoricoRepository;
import br.com.cactusdigital.erp.mobile.repository.AlertaLeituraRepository;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class AlertaHistoricoService {

    private static final Duration SILENCIO_REABERTURA = Duration.ofHours(6);

    private final AlertaHistoricoRepository alertas;
    private final AlertaLeituraRepository leituras;
    private final EscopoUsuario escopo;
    private final AlertaPushNotificador push;

    public AlertaHistoricoService(AlertaHistoricoRepository alertas, AlertaLeituraRepository leituras, EscopoUsuario escopo,
            AlertaPushNotificador push) {
        this.push = push;
        this.alertas = alertas;
        this.leituras = leituras;
        this.escopo = escopo;
    }

    /**
     * Grava o que o usuário está vendo: novo vira registro, o que já existia é atualizado, o que tinha sido
     * resolvido e voltou é reaberto (e volta a aparecer como não lido para todos), e o que sumiu dos tipos
     * avaliados é dado como resolvido.
     */
    @Transactional
    public SincronizacaoResultado sincronizar(SincronizarAlertasRequest pedido) {
        return sincronizar(escopo.empresaId(), escopo.usuarioId(), pedido);
    }

    /** Mesma regra para uma empresa explícita; sem remetente (coletor do servidor) todos os aparelhos são avisados. */
    @Transactional
    public SincronizacaoResultado sincronizar(Long empresaId, Long usuarioId, SincronizarAlertasRequest pedido) {
        Instant agora = Instant.now().truncatedTo(ChronoUnit.MICROS); // precisão do banco

        Map<String, SincronizarAlertasRequest.ItemAlerta> vistos = new HashMap<>();
        pedido.itens().forEach(item -> vistos.put(chave(item.tipo(), item.chave()), item));

        Set<String> avaliados = new HashSet<>(pedido.tiposAvaliados());
        Set<String> tipos = new HashSet<>(avaliados);
        vistos.values().forEach(item -> tipos.add(item.tipo()));
        Map<String, AlertaHistorico> existentes = tipos.isEmpty()
                ? Map.of()
                : alertas.findByEmpresaIdAndTipoIn(empresaId, tipos).stream()
                        .collect(Collectors.toMap(a -> chave(a.getTipo(), a.getChave()), a -> a));

        int novos = 0;
        int atualizados = 0;
        int reabertos = 0;
        List<String> graveNovos = new ArrayList<>();
        List<Long> reabrirLeituras = new ArrayList<>();
        for (var entrada : vistos.entrySet()) {
            var item = entrada.getValue();
            AlertaHistorico atual = existentes.get(entrada.getKey());
            if (atual == null) {
                alertas.save(AlertaHistorico.builder()
                        .empresaId(empresaId).tipo(item.tipo()).chave(item.chave())
                        .titulo(item.titulo()).detalhe(item.detalhe()).grave(item.grave())
                        .primeiraOcorrencia(agora).ultimaOcorrencia(agora).build());
                novos++;
                if (item.grave()) {
                    graveNovos.add(item.tipo());
                }
                continue;
            }
            if (atual.getResolvidoEm() != null) {
                // coletor e ERP podem divergir um pouco (limiares): quem some e volta logo não repete o aviso
                boolean voltouLogo = atual.getResolvidoEm().isAfter(agora.minus(SILENCIO_REABERTURA));
                atual.setResolvidoEm(null);
                atual.setPrimeiraOcorrencia(agora);
                reabrirLeituras.add(atual.getId());
                reabertos++;
                if (item.grave() && !voltouLogo) {
                    graveNovos.add(item.tipo());
                }
            } else {
                atualizados++;
            }
            atual.setTitulo(item.titulo());
            atual.setDetalhe(item.detalhe());
            atual.setGrave(item.grave());
            atual.setUltimaOcorrencia(agora);
        }
        if (!reabrirLeituras.isEmpty()) {
            leituras.apagarDosAlertas(reabrirLeituras);
        }

        int resolvidos = 0;
        for (var entrada : existentes.entrySet()) {
            AlertaHistorico a = entrada.getValue();
            if (a.getResolvidoEm() == null && avaliados.contains(a.getTipo()) && !vistos.containsKey(entrada.getKey())) {
                a.setResolvidoEm(agora);
                resolvidos++;
            }
        }
        if (!graveNovos.isEmpty()) {
            List<String> tiposNovos = List.copyOf(graveNovos);
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    push.avisarNovos(empresaId, usuarioId, tiposNovos, agora);
                }
            });
        }
        return new SincronizacaoResultado(novos, atualizados, reabertos, resolvidos);
    }

    @Transactional(readOnly = true)
    public Page<AlertaHistoricoResponse> listar(String tipo, boolean incluirResolvidos, Pageable pageable) {
        Long usuarioId = escopo.usuarioId();
        Page<AlertaHistorico> pagina = alertas.buscar(escopo.empresaId(), tipo, incluirResolvidos, pageable);
        Set<Long> lidos = pagina.isEmpty()
                ? Set.of()
                : new HashSet<>(leituras.alertasLidos(usuarioId, pagina.map(AlertaHistorico::getId).getContent()));
        return pagina.map(a -> resposta(a, lidos.contains(a.getId())));
    }

    @Transactional
    public AlertaHistoricoResponse marcarLido(Long id) {
        Long usuarioId = escopo.usuarioId();
        AlertaHistorico alerta = alertas.findByIdAndEmpresaId(id, escopo.empresaId())
                .orElseThrow(() -> new BusinessException(MobileErrorCode.ALERTA_NAO_ENCONTRADO));
        if (!leituras.existsByAlertaIdAndUsuarioId(id, usuarioId)) {
            leituras.save(AlertaLeitura.builder().alertaId(id).usuarioId(usuarioId).lidoEm(Instant.now()).build());
        }
        return resposta(alerta, true);
    }

    private static String chave(String tipo, String chave) {
        return tipo + "\u0000" + chave;
    }

    private static AlertaHistoricoResponse resposta(AlertaHistorico a, boolean lido) {
        return new AlertaHistoricoResponse(a.getId(), a.getTipo(), a.getChave(), a.getTitulo(), a.getDetalhe(), a.isGrave(),
                a.getPrimeiraOcorrencia(), a.getUltimaOcorrencia(), a.getResolvidoEm(), lido);
    }
}
