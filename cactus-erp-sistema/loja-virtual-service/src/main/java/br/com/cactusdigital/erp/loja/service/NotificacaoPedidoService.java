package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.text.Moeda;
import br.com.cactusdigital.erp.common.agendamento.TarefaUnica;
import br.com.cactusdigital.erp.loja.entity.EventoNotificacao;
import br.com.cactusdigital.erp.loja.entity.NotificacaoLoja;
import br.com.cactusdigital.erp.loja.entity.Pedido;
import br.com.cactusdigital.erp.loja.entity.SituacaoNotificacao;
import br.com.cactusdigital.erp.loja.notificacao.EnviadorEmail;
import br.com.cactusdigital.erp.loja.entity.ConfiguracaoLoja;
import br.com.cactusdigital.erp.loja.repository.CarrinhoRepository;
import br.com.cactusdigital.erp.loja.repository.LojaRepository;
import br.com.cactusdigital.erp.loja.repository.PedidoRepository;
import br.com.cactusdigital.erp.loja.repository.NotificacaoLojaRepository;
import br.com.cactusdigital.erp.loja.notificacao.EmailHtml;
import br.com.cactusdigital.erp.loja.notificacao.ModeloEmail;
import br.com.cactusdigital.erp.loja.entity.ModeloEmailLoja;
import br.com.cactusdigital.erp.loja.repository.ModeloEmailLojaRepository;
import java.util.Map;
import br.com.cactusdigital.erp.loja.entity.Loja;
import java.time.Duration;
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
 * tentativas por mensagem, com espera crescente entre elas.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificacaoPedidoService {

    static final int MAX_TENTATIVAS = 5;
    private static final int LOTE = 50;
    /** Espera após a 1ª, 2ª, 3ª e 4ª falha: cobre uma indisponibilidade do SMTP de algumas horas. */
    private static final List<Duration> ESPERAS = List.of(Duration.ofMinutes(1), Duration.ofMinutes(5),
            Duration.ofMinutes(30), Duration.ofHours(2));

    private final NotificacaoLojaRepository repository;
    private final EnviadorEmail enviador;
    private final PushService pushService;
    private final LojaRepository lojaRepository;
    private final ConfiguracaoLojaService configuracaoService;
    private final PedidoRepository pedidoRepository;
    private final CarrinhoRepository carrinhoRepository;
    private final ModeloEmailLojaRepository modeloRepository;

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
        pushService.pedido(pedido, evento);
        ConfiguracaoLoja config = configuracaoService.da(pedido.getLojaId());
        if (evento == EventoNotificacao.PEDIDO_CRIADO) {
            avisarLojista(pedido, config);
        }
        if (evento == EventoNotificacao.PEDIDO_CRIADO && !config.isEmailConfirmacaoCliente()
                || evento == EventoNotificacao.PEDIDO_ENVIADO && !config.isEmailEnvioCliente()) {
            return;
        }
        if (pedido.getClienteLoja() == null || repository.existsByPedidoIdAndEvento(pedido.getId(), evento)) {
            return;
        }
        if (!ModeloEmail.padroes().containsKey(evento)) {
            throw new IllegalArgumentException("Evento que não é aviso ao comprador: " + evento);
        }
        Loja loja = lojaRepository.findById(pedido.getLojaId()).orElse(null);
        var variaveis = Map.of(
                "nome", pedido.getClienteLoja().getNome().split(" ")[0],
                "pedido", "#" + pedido.getId(),
                "loja", loja == null ? "Loja" : loja.getNome());
        var modelo = modeloRepository.findByLojaIdAndEvento(pedido.getLojaId(), evento);
        String assunto = ModeloEmail.assunto(evento, modelo.map(ModeloEmailLoja::getAssunto).orElse(null), variaveis);
        var paragrafos = ModeloEmail.paragrafos(evento, modelo.map(ModeloEmailLoja::getTexto).orElse(null), variaveis);
        String corpo = montarCorpo(pedido, evento, loja, assunto, paragrafos, mensagem, config.getEmailAssinatura());
        repository.save(NotificacaoLoja.builder()
                .pedidoId(pedido.getId())
                .evento(evento)
                .destinatario(pedido.getClienteLoja().getEmail())
                .assunto(assunto)
                .corpo(corpo)
                .build());
    }

    /** E-mail HTML do marco do pedido: itens, totais, rastreio e botão para acompanhar na loja. */
    private String montarCorpo(Pedido pedido, EventoNotificacao evento, Loja loja, String assunto, List<String> paragrafos,
            String mensagem, String assinatura) {
        String lojaUrl = loja == null ? urlVitrine : urlVitrine.replace("{subdominio}", loja.getSubdominio());
        var marca = new EmailHtml.Marca(loja == null ? "Loja" : loja.getNome(), loja == null ? null : loja.getCorPrimaria(), lojaUrl);
        String numero = "#" + pedido.getId();
        var email = switch (evento) {
            case PEDIDO_CRIADO -> EmailHtml.novo(marca, "Recebemos o seu pedido " + numero, pedido.getFormaPagamento() != null && pedido.getFormaPagamento().naEntrega()
                    ? "Obrigado pela compra! O pagamento é na entrega." : "Obrigado pela compra! Falta só o pagamento.");
            case PEDIDO_PAGO -> EmailHtml.novo(marca, "Pagamento confirmado", "Pedido " + numero + " pago — já vamos separar.");
            case PEDIDO_ENVIADO -> EmailHtml.novo(marca, "Seu pedido foi enviado", "Pedido " + numero + " a caminho.");
            case PEDIDO_ENTREGUE -> EmailHtml.novo(marca, "Pedido entregue", "Pedido " + numero + " entregue.");
            case PEDIDO_CANCELADO -> EmailHtml.novo(marca, "Pedido " + numero + " cancelado", "Seu pedido foi cancelado.");
            default -> EmailHtml.novo(marca, assunto, assunto);
        };
        // o texto padrão do pedido criado manda aguardar o pagamento; não vale para quem paga na entrega
        if (!(evento == EventoNotificacao.PEDIDO_CRIADO && pedido.getFormaPagamento() != null && pedido.getFormaPagamento().naEntrega())) {
            paragrafos.forEach(email::paragrafo);
        }
        if (evento == EventoNotificacao.PEDIDO_CANCELADO && pedido.getMotivoCancelamento() != null) {
            email.paragrafo("Motivo: " + pedido.getMotivoCancelamento());
        }
        if (mensagem != null && !mensagem.isBlank()) {
            email.paragrafo(mensagem);
        }
        if (evento == EventoNotificacao.PEDIDO_ENVIADO && pedido.getCodigoRastreio() != null) {
            email.codigo("Código de rastreio" + (pedido.getTransportadora() == null ? "" : " — " + pedido.getTransportadora()),
                    pedido.getCodigoRastreio());
        }
        itensEResumo(email, pedido);
        if (evento != EventoNotificacao.PEDIDO_CANCELADO) {
            email.botao(lojaUrl + "/meus-pedidos", evento == EventoNotificacao.PEDIDO_ENVIADO ? "Acompanhar entrega" : "Ver meu pedido");
        }
        if (assinatura != null) {
            email.paragrafo(assinatura);
        }
        return email.construir();
    }

    /** E-mail ao endereço configurado pelo lojista; vale mesmo com a confirmação ao comprador desligada. */
    private void avisarLojista(Pedido pedido, ConfiguracaoLoja config) {
        if (!config.isEmailAvisoNovoPedido() || config.getEmailCopiaLojista() == null
                || repository.existsByPedidoIdAndEvento(pedido.getId(), EventoNotificacao.NOVO_PEDIDO_LOJISTA)) {
            return;
        }
        Loja loja = lojaRepository.findById(pedido.getLojaId()).orElse(null);
        var marca = new EmailHtml.Marca(loja == null ? "Loja" : loja.getNome(), loja == null ? null : loja.getCorPrimaria(), null);
        String assunto = "Novo pedido #" + pedido.getId();
        var email = EmailHtml.novo(marca, assunto, "Entrou um pedido na sua loja.")
                .paragrafo("Acompanhe o pagamento e a separação no painel da loja.")
                .rodape("Aviso enviado ao responsável pela loja. Para desligar, use Configurações da loja no painel.");
        itensEResumo(email, pedido);
        repository.save(NotificacaoLoja.builder()
                .pedidoId(pedido.getId())
                .evento(EventoNotificacao.NOVO_PEDIDO_LOJISTA)
                .destinatario(config.getEmailCopiaLojista())
                .assunto(assunto)
                .corpo(email.construir())
                .build());
    }

    private static void itensEResumo(EmailHtml email, Pedido pedido) {
        email.itens(pedido.getItens().stream()
                .map(i -> new EmailHtml.Item(i.getNomeSnapshot() + br.com.cactusdigital.erp.loja.entity.OpcaoEscolhida.descrever(i.getOpcoes()), i.getQuantidade().stripTrailingZeros().toPlainString(),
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
    }

    @TarefaUnica("notificacao-envio")
    @Scheduled(fixedDelayString = "${cactus.loja.notificacao.dispatch-delay-ms:30000}",
            initialDelayString = "${cactus.loja.notificacao.dispatch-initial-delay-ms:0}")
    public void despacharAgendado() {
        despachar();
    }

    /** Envia um lote de pendentes; falha de uma mensagem não impede as outras. Devolve quantas foram enviadas. */
    public int despachar() {
        List<NotificacaoLoja> pendentes = repository.prontasParaEnvio(SituacaoNotificacao.PENDENTE, Instant.now(), PageRequest.of(0, LOTE));
        int enviadas = 0;
        for (NotificacaoLoja n : pendentes) {
            try {
                enviarComIdentidadeDaLoja(n);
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
                } else {
                    n.setProximaTentativa(Instant.now().plus(ESPERAS.get(n.getTentativas() - 1)));
                }
            }
            // Sem transação em volta: o SMTP não segura conexão e cada resultado é gravado na hora.
            repository.save(n);
        }
        return enviadas;
    }

    /** Nome do remetente e "responder para" configurados pela loja; sem eles vale o remetente da plataforma. */
    private void enviarComIdentidadeDaLoja(NotificacaoLoja n) {
        Long lojaId = null;
        if (n.getEvento() != EventoNotificacao.NOVO_PEDIDO_LOJISTA) {
            if (n.getPedidoId() != null) {
                lojaId = pedidoRepository.findById(n.getPedidoId()).map(Pedido::getLojaId).orElse(null);
            } else if (n.getCarrinhoId() != null) {
                lojaId = carrinhoRepository.findById(n.getCarrinhoId()).map(c -> c.getLojaId()).orElse(null);
            }
        }
        ConfiguracaoLoja config = lojaId == null ? null : configuracaoService.da(lojaId);
        if (config == null || config.getEmailRemetenteNome() == null && config.getEmailResponderPara() == null) {
            enviador.enviar(n.getDestinatario(), n.getAssunto(), n.getCorpo());
        } else {
            enviador.enviar(n.getDestinatario(), n.getAssunto(), n.getCorpo(), config.getEmailRemetenteNome(), config.getEmailResponderPara());
        }
    }
}
