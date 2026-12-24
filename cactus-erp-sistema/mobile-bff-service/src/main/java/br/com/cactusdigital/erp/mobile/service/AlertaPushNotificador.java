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
    public void avisarNovos(Long empresaId, Long remetenteUsuarioId, int total, String primeiroTipo) {
        if (!envio.habilitado() || total <= 0) {
            return;
        }
        executor.submit(() -> {
            try {
                enviar(empresaId, remetenteUsuarioId, total, primeiroTipo);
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
            case "sync-erro", "sync-parada" -> "A sincronização do PDV pede atenção";
            default -> "Abra o sistema para ver";
        };
    }

    void enviar(Long empresaId, Long remetenteUsuarioId, int total, String primeiroTipo) {
        String titulo = total == 1 ? "Novo alerta no Cactus ERP" : total + " novos alertas no Cactus ERP";
        publicar(empresaId, remetenteUsuarioId, titulo, textoPublico(primeiroTipo), "/");
    }

    /** Resumo diário para todos os aparelhos da empresa; o corpo não pode levar valores. */
    public void avisarResumo(Long empresaId, String corpo) {
        if (envio.habilitado()) {
            publicar(empresaId, null, "Resumo do dia no Cactus ERP", corpo, "/m");
        }
    }

    private void publicar(Long empresaId, Long remetenteUsuarioId, String titulo, String corpo, String url) {
        byte[] mensagem = json.writeValueAsString(java.util.Map.of("titulo", titulo, "corpo", corpo, "url", url))
                .getBytes(StandardCharsets.UTF_8);
        List<PushAssinatura> destinos = assinaturas.findByEmpresaId(empresaId).stream()
                .filter(a -> !a.getUsuarioId().equals(remetenteUsuarioId)) // null = coletor: avisa todos
                .toList();
        for (PushAssinatura destino : destinos) {
            if (envio.enviar(destino, mensagem) == WebPushEnvio.Resultado.ASSINATURA_EXPIRADA) {
                assinaturas.delete(destino);
            }
        }
    }
}
