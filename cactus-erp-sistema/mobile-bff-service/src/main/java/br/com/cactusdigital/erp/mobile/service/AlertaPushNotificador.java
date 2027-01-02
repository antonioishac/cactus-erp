package br.com.cactusdigital.erp.mobile.service;

import br.com.cactusdigital.erp.common.agendamento.TarefaUnica;
import br.com.cactusdigital.erp.mobile.entity.AlertaHistorico;
import br.com.cactusdigital.erp.mobile.entity.CategoriaAviso;
import br.com.cactusdigital.erp.mobile.entity.PushAssinatura;
import br.com.cactusdigital.erp.mobile.entity.PushPreferencia;
import br.com.cactusdigital.erp.mobile.repository.AlertaHistoricoRepository;
import br.com.cactusdigital.erp.mobile.repository.PushPreferenciaRepository;
import br.com.cactusdigital.erp.mobile.push.WebPushEnvio;
import br.com.cactusdigital.erp.mobile.repository.PushAssinaturaRepository;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * Avisa por push os demais aparelhos da empresa quando um alerta novo e grave aparece, mesmo com o sistema fechado.
 * Quem acabou de ver o alerta (o usuário que sincronizou) não recebe: já está olhando para ele.
 * As preferências de cada usuário filtram os tipos; no silêncio ou dentro do intervalo de agrupamento o aviso fica
 * retido e sai somado depois, contando só o que continua aberto.
 */
@Component
public class AlertaPushNotificador {

    private static final String TITULO_RESUMO = "Resumo do dia no Cactus ERP";
    private static final Logger log = LoggerFactory.getLogger(AlertaPushNotificador.class);

    private final PushAssinaturaRepository assinaturas;
    private final PushPreferenciaRepository preferencias;
    private final AlertaHistoricoRepository alertas;
    private final ZoneId fuso;
    private final WebPushEnvio envio;
    private final ObjectMapper json;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    public AlertaPushNotificador(PushAssinaturaRepository assinaturas, PushPreferenciaRepository preferencias,
            AlertaHistoricoRepository alertas, WebPushEnvio envio, ObjectMapper json,
            @Value("${cactus.mobile.coletor.fuso:America/Sao_Paulo}") ZoneId fuso) {
        this.assinaturas = assinaturas;
        this.preferencias = preferencias;
        this.alertas = alertas;
        this.envio = envio;
        this.json = json;
        this.fuso = fuso;
    }

    /** Dispara em segundo plano; nunca atrapalha nem desfaz a sincronização. */
    public void avisarNovos(Long empresaId, Long remetenteUsuarioId, List<String> tipos, Instant desde) {
        if (!envio.habilitado() || tipos.isEmpty()) {
            return;
        }
        executor.submit(() -> {
            try {
                enviar(empresaId, remetenteUsuarioId, tipos, desde, Instant.now());
            } catch (RuntimeException e) {
                log.warn("Falha ao avisar por push a empresa {}: {}", empresaId, e.getMessage());
            }
        });
    }

    /** A tela bloqueada é pública: nada de valor, nome de pessoa ou descrição de título no texto do push. */
    static String textoPublico(String tipo) {
        return switch (tipo) {
            case "nfe-rejeitada" -> "NF-e rejeitada";
            case "pagar-vencidos" -> "Há conta a pagar vencida";
            case "pagar-hoje" -> "Há conta a pagar para hoje";
            case "reposicao" -> "Há produto acabando";
            case "margem-baixa" -> "Há produto com margem abaixo do alvo";
            case "validade-lote" -> "Há produto vencido ou perto de vencer";
            case "sync-erro", "sync-parada" -> "A sincronização do PDV pede atenção";
            default -> "Abra o sistema para ver";
        };
    }

    void enviar(Long empresaId, Long remetenteUsuarioId, List<String> tipos, Instant desde, Instant agora) {
        destinos(empresaId).forEach((usuarioId, aparelhos) -> {
            if (usuarioId.equals(remetenteUsuarioId)) { // null = coletor: avisa todos
                return;
            }
            PushPreferencia p = preferencias.findByEmpresaIdAndUsuarioId(empresaId, usuarioId).orElse(null);
            List<String> aceitos = p == null ? tipos
                    : tipos.stream().filter(t -> p.aceita(CategoriaAviso.doTipo(t))).toList();
            if (aceitos.isEmpty()) {
                return;
            }
            if (p != null && !p.podeEnviar(agora, fuso)) {
                if (p.getPendenteDesde() == null) {
                    p.setPendenteDesde(desde);
                    preferencias.save(p);
                }
                return;
            }
            publicarNovos(aparelhos, aceitos);
            if (p != null && p.getAgruparMinutos() > 0) {
                p.setUltimoAviso(agora);
                preferencias.save(p);
            }
        });
    }

    /**
     * Avisa só os aparelhos de quem recebeu a tarefa, na empresa dela. Texto genérico (tela bloqueada);
     * no silêncio ou com "outros" desligado o aviso é descartado, pois a tarefa continua na lista.
     */
    public void avisarTarefa(Long empresaId, Long usuarioId) {
        if (!envio.habilitado()) {
            return;
        }
        executor.submit(() -> {
            try {
                notificarTarefa(empresaId, usuarioId, Instant.now());
            } catch (RuntimeException e) {
                log.warn("Falha ao avisar tarefa por push na empresa {}: {}", empresaId, e.getMessage());
            }
        });
    }

    void notificarTarefa(Long empresaId, Long usuarioId, Instant agora) {
        PushPreferencia p = preferencias.findByEmpresaIdAndUsuarioId(empresaId, usuarioId).orElse(null);
        if (p != null && (!p.aceita(CategoriaAviso.OUTROS) || p.emSilencio(LocalTime.ofInstant(agora, fuso)))) {
            return;
        }
        publicar(destinos(empresaId).getOrDefault(usuarioId, List.of()),
                "Nova tarefa no Cactus ERP", "Você recebeu uma tarefa", "/m");
    }

    /** Resumo diário para todos os aparelhos da empresa; o corpo não pode levar valores. */
    public void avisarResumo(Long empresaId, String corpo) {
        if (envio.habilitado()) {
            resumir(empresaId, corpo, Instant.now());
        }
    }

    void resumir(Long empresaId, String corpo, Instant agora) {
        Map<Long, PushPreferencia> porUsuario = preferencias.findByEmpresaId(empresaId).stream()
                .collect(Collectors.toMap(PushPreferencia::getUsuarioId, Function.identity()));
        destinos(empresaId).forEach((usuarioId, aparelhos) -> {
            PushPreferencia p = porUsuario.get(usuarioId);
            if (p != null && !p.aceita(CategoriaAviso.RESUMO)) {
                return;
            }
            if (p != null && p.emSilencio(LocalTime.ofInstant(agora, fuso))) {
                p.setResumoPendente(corpo);
                preferencias.save(p);
                return;
            }
            publicar(aparelhos, TITULO_RESUMO, corpo, "/m");
        });
    }

    @Scheduled(fixedDelayString = "${cactus.mobile.push.retidos-intervalo:PT5M}", initialDelayString = "PT2M")
    @TarefaUnica("mobile-push-retidos")
    public void enviarRetidos() {
        if (envio.habilitado()) {
            enviarRetidos(Instant.now());
        }
    }

    void enviarRetidos(Instant agora) {
        for (PushPreferencia p : preferencias.comPendencia()) {
            if (!p.podeEnviar(agora, fuso)) {
                continue;
            }
            try {
                enviarRetido(p, agora);
            } catch (RuntimeException e) {
                log.warn("Falha ao enviar avisos retidos da empresa {}: {}", p.getEmpresaId(), e.getMessage());
            }
        }
    }

    private void enviarRetido(PushPreferencia p, Instant agora) {
        List<PushAssinatura> aparelhos = destinos(p.getEmpresaId()).getOrDefault(p.getUsuarioId(), List.of());
        if (p.getResumoPendente() != null && p.aceita(CategoriaAviso.RESUMO)) {
            publicar(aparelhos, TITULO_RESUMO, p.getResumoPendente(), "/m");
        }
        if (p.getPendenteDesde() != null) {
            List<String> tipos = alertas.gravesAbertosDesde(p.getEmpresaId(), p.getPendenteDesde()).stream()
                    .map(AlertaHistorico::getTipo)
                    .filter(t -> p.aceita(CategoriaAviso.doTipo(t)))
                    .toList();
            if (!tipos.isEmpty()) {
                publicarNovos(aparelhos, tipos);
                p.setUltimoAviso(agora);
            }
        }
        p.setPendenteDesde(null);
        p.setResumoPendente(null);
        preferencias.save(p);
    }

    private Map<Long, List<PushAssinatura>> destinos(Long empresaId) {
        return assinaturas.findByEmpresaId(empresaId).stream()
                .collect(Collectors.groupingBy(PushAssinatura::getUsuarioId));
    }

    private void publicarNovos(List<PushAssinatura> aparelhos, List<String> tipos) {
        String titulo = tipos.size() == 1 ? "Novo alerta no Cactus ERP" : tipos.size() + " novos alertas no Cactus ERP";
        publicar(aparelhos, titulo, textoPublico(tipos.get(0)), "/");
    }

    private void publicar(List<PushAssinatura> aparelhos, String titulo, String corpo, String url) {
        byte[] mensagem = json.writeValueAsString(java.util.Map.of("titulo", titulo, "corpo", corpo, "url", url))
                .getBytes(StandardCharsets.UTF_8);
        for (PushAssinatura destino : aparelhos) {
            if (envio.enviar(destino, mensagem) == WebPushEnvio.Resultado.ASSINATURA_EXPIRADA) {
                assinaturas.delete(destino);
            }
        }
    }
}
