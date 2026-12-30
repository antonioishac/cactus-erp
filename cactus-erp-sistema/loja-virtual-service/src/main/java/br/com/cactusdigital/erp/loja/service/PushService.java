package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.agendamento.TarefaUnica;
import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.loja.dto.PushDtos;
import br.com.cactusdigital.erp.loja.entity.*;
import br.com.cactusdigital.erp.loja.notificacao.EnviadorPush;
import br.com.cactusdigital.erp.loja.repository.LojaRepository;
import br.com.cactusdigital.erp.loja.repository.PedidoRepository;
import br.com.cactusdigital.erp.loja.repository.PushDispositivoRepository;
import br.com.cactusdigital.erp.loja.repository.PushNotificacaoRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Aparelhos, central e outbox de push. Todo acesso público exige loja + aparelho + token. */
@Service
@RequiredArgsConstructor
public class PushService {

    private static final int MAX_TENTATIVAS = 5;

    private final PushDispositivoRepository dispositivos;
    private final PushNotificacaoRepository notificacoes;
    private final LojaRepository lojaRepository;
    private final PedidoRepository pedidoRepository;
    private final br.com.cactusdigital.erp.loja.repository.CarrinhoRepository carrinhoRepository;
    @org.springframework.beans.factory.annotation.Autowired
    @org.springframework.context.annotation.Lazy
    private ContaClienteService contaCliente;
    private final EnviadorPush enviador;

    @Transactional
    public PushDtos.Dispositivo registrar(String subdominio, String sessao, PushDtos.Registro r) {
        Long lojaId = loja(subdominio).getId();
        Long cliente = contaCliente.clienteDaSessao(lojaId, sessao).orElse(null);
        PushDispositivo d = dispositivos.findByLojaIdAndTokenHash(lojaId, hash(r.token())).orElseGet(() ->
                PushDispositivo.builder().lojaId(lojaId).token(r.token()).tokenHash(hash(r.token())).build());
        // O aparelho mudou de dono (ou saiu): os avisos do comprador anterior somem.
        if (d.getClienteLojaId() != null && !d.getClienteLojaId().equals(cliente)) {
            notificacoes.apagarDoDispositivo(d.getId());
            dispositivos.deixarDeAcompanhar(d.getId());
        }
        d.setClienteLojaId(cliente);
        d.setPlataforma(r.plataforma());
        d.setAtivo(true);
        consentimento(d, r.aceitaMarketing());
        d = dispositivos.save(d);
        return new PushDtos.Dispositivo(d.getId(), d.isAceitaMarketing());
    }

    @Transactional
    public PushDtos.Dispositivo preferencias(String subdominio, Long id, PushDtos.Preferencias p) {
        PushDispositivo d = exigirPosse(subdominio, id, p.token());
        consentimento(d, p.aceitaMarketing());
        return new PushDtos.Dispositivo(d.getId(), d.isAceitaMarketing());
    }

    @Transactional
    public void desligar(String subdominio, Long id, String token) {
        PushDispositivo d = exigirPosse(subdominio, id, token);
        desvincular(d);
        d.setAtivo(false);
    }

    /** Compra sem login: o token do carrinho prova a posse do pedido e o aparelho passa a receber o status dele. */
    @Transactional
    public void acompanhar(String subdominio, Long id, String token, String carrinhoToken) {
        PushDispositivo d = exigirPosse(subdominio, id, token);
        Pedido pedido = carrinhoRepository.findByToken(carrinhoToken)
                .flatMap(c -> pedidoRepository.findByCarrinhoId(c.getId()))
                .filter(p -> p.getLojaId().equals(d.getLojaId()))
                .orElseThrow(() -> NotFoundException.of("Pedido do carrinho", carrinhoToken));
        dispositivos.acompanhar(d.getId(), pedido.getId());
    }

    /** Exclusão da conta (LGPD): os aparelhos deixam de ser do comprador. */
    @Transactional
    public void esquecerCliente(Long clienteId) {
        dispositivos.findByClienteLojaId(clienteId).forEach(this::desvincular);
        dispositivos.esquecerPedidosDoCliente(clienteId);
    }

    @Transactional(readOnly = true)
    public List<PushDtos.Notificacao> central(String subdominio, Long dispositivoId, String token) {
        exigirPosse(subdominio, dispositivoId, token);
        return notificacoes.findTop50ByDispositivoIdOrderByIdDesc(dispositivoId).stream()
                .map(n -> new PushDtos.Notificacao(n.getId(), n.getTitulo(), n.getTexto(), n.getImagemUrl(), n.getDestinoTipo(),
                        n.getDestinoId(), n.getDataCriacao(), n.getLidaEm()))
                .toList();
    }

    @Transactional
    public void aberta(String subdominio, Long notificacaoId, PushDtos.Abertura a) {
        exigirPosse(subdominio, a.dispositivoId(), a.token());
        PushNotificacao n = notificacoes.findByIdAndDispositivoId(notificacaoId, a.dispositivoId())
                .orElseThrow(() -> NotFoundException.of("Notificação", notificacaoId));
        if (n.getLidaEm() == null) {
            n.setLidaEm(Instant.now());
        }
    }

    /** Aviso transacional de um marco do pedido; roda na transação de quem mudou o pedido. */
    @Transactional
    public void pedido(Pedido p, EventoNotificacao evento) {
        String numero = "#" + p.getId();
        boolean saiu = p.getEtapa() == EtapaDelivery.SAIU_PARA_ENTREGA;
        String[] aviso = switch (evento) {
            case PEDIDO_CRIADO -> new String[] {"Pedido recebido", "Recebemos o pedido " + numero + "."};
            case PEDIDO_PAGO -> new String[] {"Pagamento confirmado", "Pedido " + numero + " pago."};
            case PEDIDO_ENVIADO -> saiu
                    ? new String[] {"Saiu para entrega", "O pedido " + numero + " está a caminho."}
                    : new String[] {"Pedido enviado", "O pedido " + numero + " foi enviado."};
            case PEDIDO_ENTREGUE -> new String[] {"Pedido entregue", "Pedido " + numero + " entregue. Que tal avaliar?"};
            case PEDIDO_CANCELADO -> new String[] {"Pedido cancelado", "O pedido " + numero + " foi cancelado."};
            case DEVOLUCAO_APROVADA -> new String[] {"Devolução aprovada", "Veja a devolução do pedido " + numero + "."};
            case DEVOLUCAO_RECUSADA -> new String[] {"Devolução recusada", "Veja a devolução do pedido " + numero + "."};
            case DEVOLUCAO_CONCLUIDA -> new String[] {"Devolução concluída", "Devolução do pedido " + numero + " concluída."};
            default -> null;
        };
        if (aviso != null) {
            doPedido(p, evento.name(), aviso[0], aviso[1]);
        }
    }

    /** Em preparo e pronto; "saiu para entrega" vem do aviso de envio. */
    @Transactional
    public void etapa(Pedido p, EtapaDelivery etapa) {
        String numero = "#" + p.getId();
        if (etapa == EtapaDelivery.EM_PREPARO) {
            doPedido(p, etapa.name(), "Pedido em preparo", "Estamos preparando o pedido " + numero + ".");
        } else if (etapa == EtapaDelivery.PRONTO) {
            boolean retirada = FreteService.RETIRADA_NA_LOJA.equals(p.getServicoFrete());
            doPedido(p, etapa.name(), "Pedido pronto",
                    "O pedido " + numero + (retirada ? " está pronto para retirada." : " está pronto."));
        }
    }

    @Transactional
    public void pagamento(PagamentoPedido pagamento) {
        SituacaoPagamento s = pagamento.getSituacao();
        String titulo = s == SituacaoPagamento.RECUSADO ? "Pagamento recusado"
                : s == SituacaoPagamento.EXPIRADO ? "Pagamento expirado"
                : s == SituacaoPagamento.REEMBOLSADO ? "Pagamento reembolsado" : null;
        if (titulo != null) {
            pedidoRepository.findById(pagamento.getPedidoId()).ifPresent(p -> doPedido(p,
                    "PAG" + pagamento.getId() + s.name(), titulo, titulo + " no pedido #" + p.getId() + "."));
        }
    }

    private void doPedido(Pedido p, String marco, String titulo, String texto) {
        if (p.getClienteLoja() == null) {
            return;
        }
        String chave = "P" + p.getId() + ":" + marco;
        dispositivos.doPedido(p.getLojaId(), p.getClienteLoja().getId(), p.getId()).stream()
                .filter(d -> !notificacoes.existsByDispositivoIdAndChave(d.getId(), chave))
                .forEach(d -> notificacoes.save(PushNotificacao.builder().dispositivoId(d.getId()).chave(chave)
                        .titulo(titulo).texto(texto).destinoTipo("PEDIDO").destinoId(p.getId())
                        .situacao(SituacaoNotificacao.PENDENTE).build()));
    }

    @TarefaUnica("push-envio")
    @Scheduled(fixedDelayString = "${cactus.loja.push.dispatch-delay-ms:15000}")
    public void despacharAgendado() {
        despachar();
    }

    public int despachar() {
        int enviadas = 0;
        for (PushNotificacao n : notificacoes.findBySituacaoOrderByIdAsc(SituacaoNotificacao.PENDENTE, PageRequest.of(0, 200))) {
            PushDispositivo d = dispositivos.findById(n.getDispositivoId()).orElseThrow();
            try {
                if (!d.isAtivo()) {
                    throw new EnviadorPush.TokenInvalido();
                }
                enviador.enviar(d.getToken(), n.getTitulo(), n.getTexto(), n.getImagemUrl(), Map.of(
                        "notificacaoId", String.valueOf(n.getId()), "destinoTipo", n.getDestinoTipo(),
                        "destinoId", n.getDestinoId() == null ? "" : String.valueOf(n.getDestinoId())));
                n.setSituacao(SituacaoNotificacao.ENVIADA);
                n.setDataEnvio(Instant.now());
                n.setUltimoErro(null);
                enviadas++;
            } catch (RuntimeException e) {
                n.setTentativas(n.getTentativas() + 1);
                String erro = String.valueOf(e.getMessage());
                n.setUltimoErro(erro.substring(0, Math.min(erro.length(), 300)));
                if (e instanceof EnviadorPush.TokenInvalido) {
                    dispositivos.findById(d.getId()).ifPresent(atual -> {
                        atual.setAtivo(false);
                        dispositivos.save(atual);
                    });
                    n.setSituacao(SituacaoNotificacao.FALHA);
                } else if (n.getTentativas() >= MAX_TENTATIVAS) {
                    n.setSituacao(SituacaoNotificacao.FALHA);
                }
            }
            gravarResultado(n);
        }
        return enviadas;
    }

    /** Relê antes de gravar: o aparelho pode ter lido ou apagado o aviso durante o envio. */
    private void gravarResultado(PushNotificacao enviada) {
        notificacoes.findById(enviada.getId()).ifPresent(atual -> {
            atual.setSituacao(enviada.getSituacao());
            atual.setDataEnvio(enviada.getDataEnvio());
            atual.setUltimoErro(enviada.getUltimoErro());
            atual.setTentativas(enviada.getTentativas());
            notificacoes.save(atual);
        });
    }

    private void desvincular(PushDispositivo d) {
        notificacoes.apagarDoDispositivo(d.getId());
        dispositivos.deixarDeAcompanhar(d.getId());
        d.setClienteLojaId(null);
        consentimento(d, false);
    }

    private static void consentimento(PushDispositivo d, boolean aceita) {
        if (aceita && !d.isAceitaMarketing()) {
            d.setConsentimentoEm(Instant.now());
            d.setRevogadoEm(null);
        } else if (!aceita && d.isAceitaMarketing()) {
            d.setRevogadoEm(Instant.now());
        }
        d.setAceitaMarketing(aceita);
    }

    /** Aparelho de outra loja ou token errado respondem igual a inexistente. */
    private PushDispositivo exigirPosse(String subdominio, Long id, String token) {
        Long lojaId = loja(subdominio).getId();
        return dispositivos.findById(id)
                .filter(d -> d.getLojaId().equals(lojaId) && token != null && d.getTokenHash().equals(hash(token)))
                .orElseThrow(() -> NotFoundException.of("Aparelho", id));
    }

    private Loja loja(String subdominio) {
        return lojaRepository.findBySubdominioAndSituacaoAndSituacaoAssinatura(
                        subdominio.toLowerCase(Locale.ROOT), Situacao.ATIVO, SituacaoAssinatura.ATIVA)
                .orElseThrow(() -> NotFoundException.of("Loja", subdominio));
    }

    private static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
