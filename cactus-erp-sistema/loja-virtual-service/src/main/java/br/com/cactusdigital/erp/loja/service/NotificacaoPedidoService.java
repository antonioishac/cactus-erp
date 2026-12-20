package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.text.Moeda;
import br.com.cactusdigital.erp.common.agendamento.TarefaUnica;
import br.com.cactusdigital.erp.loja.entity.EventoNotificacao;
import br.com.cactusdigital.erp.loja.entity.NotificacaoLoja;
import br.com.cactusdigital.erp.loja.entity.Pedido;
import br.com.cactusdigital.erp.loja.entity.SituacaoNotificacao;
import br.com.cactusdigital.erp.loja.notificacao.EnviadorEmail;
import br.com.cactusdigital.erp.loja.repository.LojaRepository;
import br.com.cactusdigital.erp.loja.repository.NotificacaoLojaRepository;
import br.com.cactusdigital.erp.loja.notificacao.EmailHtml;
import br.com.cactusdigital.erp.loja.entity.Loja;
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
    private final LojaRepository lojaRepository;

    @Value("${cactus.loja.vitrine.url:http://localhost:3000}")
    private String urlVitrine;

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
        String corpo = montarCorpo(pedido, evento, assunto, mensagem);
        repository.save(NotificacaoLoja.builder()
                .pedidoId(pedido.getId())
                .evento(evento)
                .destinatario(pedido.getClienteLoja().getEmail())
                .assunto(assunto)
                .corpo(corpo)
                .build());
    }

    /** E-mail HTML do marco do pedido: itens, totais, rastreio e botão para acompanhar na loja. */
    private String montarCorpo(Pedido pedido, EventoNotificacao evento, String assunto, String mensagem) {
        Loja loja = lojaRepository.findById(pedido.getLojaId()).orElse(null);
        String lojaUrl = loja == null ? urlVitrine : urlVitrine.replace("{subdominio}", loja.getSubdominio());
        var marca = new EmailHtml.Marca(loja == null ? "Loja" : loja.getNome(), loja == null ? null : loja.getCorPrimaria(), lojaUrl);
        String nome = pedido.getClienteLoja().getNome().split(" ")[0];
        String numero = "#" + pedido.getId();
        var email = switch (evento) {
            case PEDIDO_CRIADO -> EmailHtml.novo(marca, "Recebemos o seu pedido " + numero, "Obrigado pela compra! Falta só o pagamento.")
                    .paragrafo("Olá, " + nome + "! Seu pedido foi recebido e está reservado para você. Assim que o pagamento for "
                            + "confirmado, avisamos por aqui.");
            case PEDIDO_PAGO -> EmailHtml.novo(marca, "Pagamento confirmado", "Pedido " + numero + " pago — já vamos separar.")
                    .paragrafo("Olá, " + nome + "! Recebemos o pagamento do pedido " + numero + ". Agora é com a gente: vamos separar "
                            + "seus itens e avisar quando saírem para entrega.");
            case PEDIDO_ENVIADO -> EmailHtml.novo(marca, "Seu pedido foi enviado", "Pedido " + numero + " a caminho.")
                    .paragrafo("Olá, " + nome + "! Boa notícia: o pedido " + numero + " já está a caminho.");
            case PEDIDO_ENTREGUE -> EmailHtml.novo(marca, "Pedido entregue", "Pedido " + numero + " entregue.")
                    .paragrafo("Olá, " + nome + "! Consta que o pedido " + numero + " foi entregue. Esperamos que você goste! "
                            + "Se algo não saiu como esperado, é só responder este e-mail.");
            case PEDIDO_CANCELADO -> EmailHtml.novo(marca, "Pedido " + numero + " cancelado", "Seu pedido foi cancelado.")
                    .paragrafo("Olá, " + nome + ". O pedido " + numero + " foi cancelado."
                            + (pedido.getMotivoCancelamento() == null ? "" : " Motivo: " + pedido.getMotivoCancelamento())
                            + " Se você já pagou, o valor será devolvido pela mesma forma de pagamento.");
            default -> EmailHtml.novo(marca, assunto, assunto).paragrafo("Olá, " + nome + "!");
        };
        if (mensagem != null && !mensagem.isBlank()) {
            email.paragrafo(mensagem);
        }
        if (evento == EventoNotificacao.PEDIDO_ENVIADO && pedido.getCodigoRastreio() != null) {
            email.codigo("Código de rastreio" + (pedido.getTransportadora() == null ? "" : " — " + pedido.getTransportadora()),
                    pedido.getCodigoRastreio());
        }
        email.itens(pedido.getItens().stream()
                .map(i -> new EmailHtml.Item(i.getNomeSnapshot(), i.getQuantidade().stripTrailingZeros().toPlainString(),
                        Moeda.reais(i.getValorTotal())))
                .toList());
        var resumo = new java.util.ArrayList<EmailHtml.LinhaResumo>();
        resumo.add(new EmailHtml.LinhaResumo("Subtotal", Moeda.reais(pedido.getValorSubtotal()), false));
        if (pedido.getValorDesconto() != null && pedido.getValorDesconto().signum() > 0) {
            resumo.add(new EmailHtml.LinhaResumo("Desconto", "- " + Moeda.reais(pedido.getValorDesconto()), false));
        }
        if (pedido.getValorFrete() != null) {
            resumo.add(new EmailHtml.LinhaResumo("Frete", pedido.getValorFrete().signum() == 0 ? "Grátis" : Moeda.reais(pedido.getValorFrete()), false));
        }
        resumo.add(new EmailHtml.LinhaResumo("Total", Moeda.reais(pedido.getValorTotal()), true));
        email.resumo(resumo);
        if (evento != EventoNotificacao.PEDIDO_CANCELADO) {
            email.botao(lojaUrl + "/meus-pedidos", evento == EventoNotificacao.PEDIDO_ENVIADO ? "Acompanhar entrega" : "Ver meu pedido");
        }
        return email.construir();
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
