package br.com.cactusdigital.erp.mobile.coletor;

import br.com.cactusdigital.erp.common.agendamento.TarefaUnica;
import br.com.cactusdigital.erp.mobile.repository.PushAssinaturaRepository;
import br.com.cactusdigital.erp.mobile.service.AlertaPushNotificador;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Push diário avisando que o resumo está pronto. Cita só os blocos que têm dado; os números ficam no sistema, onde
 * o cartão da tela Início os busca com a permissão de quem abriu.
 */
@Component
@ConditionalOnProperty(name = "cactus.mobile.resumo.habilitado", havingValue = "true")
public class ResumoDiario {

    private static final Logger log = LoggerFactory.getLogger(ResumoDiario.class);

    private final FontesErp fontes;
    private final PushAssinaturaRepository assinaturas;
    private final AlertaPushNotificador notificador;
    private final ZoneId fuso;

    public ResumoDiario(FontesErp fontes, PushAssinaturaRepository assinaturas, AlertaPushNotificador notificador,
            @Value("${cactus.mobile.coletor.fuso:America/Sao_Paulo}") ZoneId fuso) {
        this.fontes = fontes;
        this.assinaturas = assinaturas;
        this.notificador = notificador;
        this.fuso = fuso;
    }

    @Scheduled(cron = "${cactus.mobile.resumo.cron:0 0 8 * * *}", zone = "${cactus.mobile.coletor.fuso:America/Sao_Paulo}")
    @TarefaUnica("mobile-resumo-diario")
    public void enviar() {
        LocalDate ontem = LocalDate.now(fuso).minusDays(1);
        for (Long empresaId : assinaturas.empresas()) {
            try {
                List<String> blocos = blocos(empresaId, ontem);
                if (!blocos.isEmpty()) {
                    notificador.avisarResumo(empresaId, "Para conferir: " + String.join(", ", blocos) + ".");
                }
            } catch (RuntimeException e) {
                log.warn("Resumo diário falhou na empresa {}: {}", empresaId, e.getMessage());
            }
        }
    }

    private List<String> blocos(Long empresaId, LocalDate ontem) {
        List<String> blocos = new ArrayList<>();
        bloco(blocos, "vendas de ontem", empresaId, () -> fontes.vendasNoDia(empresaId, ontem) > 0);
        bloco(blocos, "rupturas", empresaId, () -> fontes.reposicao(empresaId).stream()
                .anyMatch(r -> r.diasCobertura() != null && r.diasCobertura().signum() <= 0));
        bloco(blocos, "produtos vencendo", empresaId,
                () -> !fontes.lotesVencendo(empresaId, ColetorAlertas.DIAS_VALIDADE).isEmpty());
        bloco(blocos, "divergências de estoque", empresaId, () -> fontes.saldosNegativos(empresaId) > 0);
        return blocos;
    }

    /** Fonte fora do ar ou sem permissão: o bloco é omitido. */
    private static void bloco(List<String> blocos, String nome, Long empresaId, BooleanSupplier temDado) {
        try {
            if (temDado.getAsBoolean()) {
                blocos.add(nome);
            }
        } catch (RuntimeException e) {
            log.warn("Resumo diário: {} indisponível para a empresa {}: {}", nome, empresaId, e.getMessage());
        }
    }
}
