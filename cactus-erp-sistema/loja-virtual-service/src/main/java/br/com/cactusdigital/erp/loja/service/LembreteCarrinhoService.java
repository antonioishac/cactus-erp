package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.agendamento.TarefaUnica;
import br.com.cactusdigital.erp.loja.entity.Carrinho;
import br.com.cactusdigital.erp.loja.entity.EventoNotificacao;
import br.com.cactusdigital.erp.loja.entity.ItemCarrinho;
import br.com.cactusdigital.erp.loja.entity.NotificacaoLoja;
import br.com.cactusdigital.erp.loja.repository.CarrinhoRepository;
import br.com.cactusdigital.erp.loja.repository.NotificacaoLojaRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lembrete de carrinho abandonado: um único aviso por carrinho (UNIQUE carrinho_id+evento), só para quem informou
 * o e-mail e só enquanto o abandono é recente. Vai pela mesma outbox/despachante dos avisos de pedido.
 */
@Service
@RequiredArgsConstructor
public class LembreteCarrinhoService {

    private final CarrinhoRepository carrinhoRepository;
    private final NotificacaoLojaRepository notificacaoRepository;

    @Value("${cactus.loja.carrinho.lembrete-janela-horas:48}")
    private long janelaHoras;

    @TarefaUnica("carrinho-lembrete")
    @Scheduled(cron = "${cactus.loja.carrinho.lembrete-cron:0 */10 * * * *}")
    @Transactional
    public int registrarLembretes() {
        int registrados = 0;
        for (Carrinho c : carrinhoRepository.buscarParaLembrete(Instant.now().minus(janelaHoras, ChronoUnit.HOURS))) {
            if (c.getItens().isEmpty()) {
                continue;
            }
            String itens = c.getItens().stream()
                    .map((ItemCarrinho i) -> "- " + i.getVarianteProdutoLoja().getProdutoLoja().getNome() + " x"
                            + i.getQuantidade().stripTrailingZeros().toPlainString())
                    .collect(Collectors.joining("\n"));
            try {
                notificacaoRepository.saveAndFlush(NotificacaoLoja.builder()
                        .carrinhoId(c.getId())
                        .evento(EventoNotificacao.CARRINHO_ABANDONADO)
                        .destinatario(c.getEmail())
                        .assunto("Você esqueceu itens no carrinho")
                        .corpo("Olá!\n\nSeus itens ainda estão esperando por você:\n" + itens
                                + "\n\nVolte à loja para concluir a compra.")
                        .build());
                registrados++;
            } catch (DataIntegrityViolationException jaRegistrado) {
                // outra instância registrou primeiro: idempotente
            }
        }
        return registrados;
    }
}
