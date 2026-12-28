package br.com.cactusdigital.erp.vendas.service;

import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Vence sozinho o orçamento ENVIADO/APROVADO cuja validade passou. */
@Slf4j
@Component
@RequiredArgsConstructor
public class ExpiracaoOrcamentoScheduler {

    private final VendaOrcamentoService service;

    @Scheduled(cron = "${cactus.vendas.orcamento.expiracao-cron:0 5 * * * *}")
    public void expirar() {
        int quantidade = service.expirarVencidos(LocalDate.now());
        if (quantidade > 0) {
            log.info("{} orçamento(s) expirado(s) por validade vencida", quantidade);
        }
    }
}
