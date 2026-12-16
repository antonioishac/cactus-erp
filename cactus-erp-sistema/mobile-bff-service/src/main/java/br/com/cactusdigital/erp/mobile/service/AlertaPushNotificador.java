package br.com.cactusdigital.erp.mobile.service;

import br.com.cactusdigital.erp.mobile.entity.PushAssinatura;
import br.com.cactusdigital.erp.mobile.push.WebPushEnvio;
import br.com.cactusdigital.erp.mobile.repository.PushAssinaturaRepository;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * Avisa por push os demais aparelhos da empresa quando um alerta novo e grave aparece, mesmo com o sistema fechado.
 * Quem acabou de ver o alerta (o usuário que sincronizou) não recebe: já está olhando para ele.
 */
@Component
public class AlertaPushNotificador {

    private static final Logger log = LoggerFactory.getLogger(AlertaPushNotificador.class);

    private final PushAssinaturaRepository assinaturas;
    private final WebPushEnvio envio;
    private final ObjectMapper json;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    public AlertaPushNotificador(PushAssinaturaRepository assinaturas, WebPushEnvio envio, ObjectMapper json) {
        this.assinaturas = assinaturas;
        this.envio = envio;
        this.json = json;
    }

    /** Dispara em segundo plano; nunca atrapalha nem desfaz a sincronização. */
    public void avisarNovos(Long empresaId, Long remetenteUsuarioId, int total, String primeiroTitulo) {
        if (!envio.habilitado() || total <= 0) {
            return;
        }
        executor.submit(() -> {
            try {
                enviar(empresaId, remetenteUsuarioId, total, primeiroTitulo);
            } catch (RuntimeException e) {
                log.warn("Falha ao avisar por push a empresa {}: {}", empresaId, e.getMessage());
            }
        });
    }

    void enviar(Long empresaId, Long remetenteUsuarioId, int total, String primeiroTitulo) {
        String titulo = total == 1 ? "Novo alerta no Cactus ERP" : total + " novos alertas no Cactus ERP";
        byte[] mensagem = json.writeValueAsString(java.util.Map.of("titulo", titulo, "corpo", primeiroTitulo, "url", "/"))
                .getBytes(StandardCharsets.UTF_8);
        List<PushAssinatura> destinos = assinaturas.findByEmpresaId(empresaId).stream()
                .filter(a -> !a.getUsuarioId().equals(remetenteUsuarioId))
                .toList();
        for (PushAssinatura destino : destinos) {
            if (envio.enviar(destino, mensagem) == WebPushEnvio.Resultado.ASSINATURA_EXPIRADA) {
                assinaturas.delete(destino);
            }
        }
    }
}
