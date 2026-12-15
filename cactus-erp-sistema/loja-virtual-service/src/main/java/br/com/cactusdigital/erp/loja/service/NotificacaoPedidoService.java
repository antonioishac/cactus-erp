package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.text.Moeda;
import br.com.cactusdigital.erp.common.agendamento.TarefaUnica;
import br.com.cactusdigital.erp.loja.entity.EventoNotificacao;
import br.com.cactusdigital.erp.loja.entity.NotificacaoLoja;
import br.com.cactusdigital.erp.loja.entity.Pedido;
import br.com.cactusdigital.erp.loja.entity.SituacaoNotificacao;
import br.com.cactusdigital.erp.loja.notificacao.EnviadorEmail;
import br.com.cactusdigital.erp.loja.repository.NotificacaoLojaRepository;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Notificações transacionais por e-mail. {@link #registrar} grava na outbox dentro da transação que mudou o pedido
 * (se o pedido reverter, a mensagem também); {@link #despachar} envia fora dela, com até {@value #MAX_TENTATIVAS}
 * tentativas por mensagem.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificacaoPedidoService {

    static final int MAX_TENTATIVAS = 5;
    private static final int LOTE = 50;

    private final NotificacaoLojaRepository repository;
    private final EnviadorEmail enviador;

    @Value("${cactus.loja.notificacao.loja-nome-fallback:Loja}")
    private String lojaNomeFallback;

    /** Idempotente por (pedido, evento): chamar duas vezes não duplica o aviso. */
    @Transactional
    public void registrar(Pedido pedido, EventoNotificacao evento) {
        registrar(pedido, evento, null);
    }

    /** @param mensagem texto da loja incluído no corpo (devoluções) */
    @Transactional
    public void registrar(Pedido pedido, EventoNotificacao evento, String mensagem) {
        if (pedido.getClienteLoja() == null || repository.existsByPedidoIdAndEvento(pedido.getId(), evento)) {
            return;
        }
        String numero = "#" + pedido.getId();
        String assunto = switch (evento) {
            case PEDIDO_CRIADO -> "Recebemos o seu pedido " + numero;
            case PEDIDO_PAGO -> "Pagamento confirmado — pedido " + numero;
            case PEDIDO_ENVIADO -> "Seu pedido " + numero + " foi enviado";
            case PEDIDO_ENTREGUE -> "Seu pedido " + numero + " foi entregue";
            case PEDIDO_CANCELADO -> "Pedido " + numero + " cancelado";
            case DEVOLUCAO_SOLICITADA -> "Recebemos o pedido de devolução " + numero;
            case DEVOLUCAO_APROVADA -> "Devolução aprovada — pedido " + numero;
            case DEVOLUCAO_RECUSADA -> "Devolução não aprovada — pedido " + numero;
            case DEVOLUCAO_CONCLUIDA -> "Devolução concluída — pedido " + numero;
            case CARRINHO_ABANDONADO, ACESSO_CONTA, MENSALIDADE_GERADA, MENSALIDADE_VENCIDA ->
                    throw new IllegalArgumentException("Evento sem pedido: " + evento);
        };
        String corpo = "Olá, " + pedido.getClienteLoja().getNome() + "!\n\n" + assunto + ".\nTotal: "
                + Moeda.reais(pedido.getValorTotal())
                + (evento == EventoNotificacao.PEDIDO_ENVIADO && pedido.getCodigoRastreio() != null
                        ? "\nRastreio" + (pedido.getTransportadora() != null ? " (" + pedido.getTransportadora() + ")" : "")
                                + ": " + pedido.getCodigoRastreio() : "")
                + (evento == EventoNotificacao.PEDIDO_CANCELADO && pedido.getMotivoCancelamento() != null
                        ? "\nMotivo: " + pedido.getMotivoCancelamento() : "")
                + (mensagem == null || mensagem.isBlank() ? "" : "\n\n" + mensagem)
                + "\n\n" + lojaNomeFallback;
        repository.save(NotificacaoLoja.builder()
                .pedidoId(pedido.getId())
                .evento(evento)
                .destinatario(pedido.getClienteLoja().getEmail())
                .assunto(assunto)
                .corpo(corpo)
                .build());
    }

    @TarefaUnica("notificacao-envio")
    @Scheduled(fixedDelayString = "${cactus.loja.notificacao.dispatch-delay-ms:30000}")
    @Transactional
    public void despacharAgendado() {
        despachar();
    }

    /** Envia um lote de pendentes; falha de uma mensagem não impede as outras. Devolve quantas foram enviadas. */
    @Transactional
    public int despachar() {
        List<NotificacaoLoja> pendentes = repository.findBySituacaoOrderByIdAsc(SituacaoNotificacao.PENDENTE, PageRequest.of(0, LOTE));
        int enviadas = 0;
        for (NotificacaoLoja n : pendentes) {
            try {
                enviador.enviar(n.getDestinatario(), n.getAssunto(), n.getCorpo());
                n.setSituacao(SituacaoNotificacao.ENVIADA);
                n.setDataEnvio(Instant.now());
                n.setUltimoErro(null);
                if (n.getEvento() == EventoNotificacao.ACESSO_CONTA) {
                    n.setCorpo("(link de acesso removido após o envio)");
                }
                enviadas++;
            } catch (RuntimeException e) {
                n.setTentativas(n.getTentativas() + 1);
                String erro = String.valueOf(e.getMessage());
                n.setUltimoErro(erro.length() > 300 ? erro.substring(0, 300) : erro);
                if (n.getTentativas() >= MAX_TENTATIVAS) {
                    n.setSituacao(SituacaoNotificacao.FALHA);
                    log.error("Notificação {} esgotou as tentativas: {}", n.getId(), erro);
                }
            }
        }
        return enviadas;
    }
}
