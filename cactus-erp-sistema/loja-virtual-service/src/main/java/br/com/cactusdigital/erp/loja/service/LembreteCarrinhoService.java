package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.agendamento.TarefaUnica;
import br.com.cactusdigital.erp.loja.entity.Carrinho;
import br.com.cactusdigital.erp.loja.entity.EventoNotificacao;
import br.com.cactusdigital.erp.loja.entity.ItemCarrinho;
import br.com.cactusdigital.erp.loja.entity.NotificacaoLoja;
import br.com.cactusdigital.erp.common.text.Moeda;
import br.com.cactusdigital.erp.loja.notificacao.EmailHtml;
import br.com.cactusdigital.erp.loja.repository.CarrinhoRepository;
import br.com.cactusdigital.erp.loja.repository.LojaRepository;
import br.com.cactusdigital.erp.loja.repository.NotificacaoLojaRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lembrete de carrinho abandonado: um único aviso por carrinho (UNIQUE carrinho_id+evento), só para quem informou
 * o e-mail para isso (consentimento), não se descadastrou, não comprou depois e está dentro do limite por dia e por
 * semana; e só enquanto o abandono é recente. Vai pela mesma outbox/despachante dos avisos de pedido.
 */
@Service
@RequiredArgsConstructor
public class LembreteCarrinhoService {

    private final CarrinhoRepository carrinhoRepository;
    private final ConfiguracaoLojaService configuracaoService;
    private final NotificacaoLojaRepository notificacaoRepository;
    private final LojaRepository lojaRepository;
    private final br.com.cactusdigital.erp.loja.repository.ModeloEmailLojaRepository modeloRepository;

    @Value("${cactus.loja.vitrine.url:http://localhost:3000}")
    private String urlVitrine;

    @Value("${cactus.loja.carrinho.lembrete-janela-horas:48}")
    private long janelaHoras;

    @Value("${cactus.loja.carrinho.lembrete-max-dia:1}")
    private long maxPorDia;

    @Value("${cactus.loja.carrinho.lembrete-max-semana:3}")
    private long maxPorSemana;

    @TarefaUnica("carrinho-lembrete")
    @Scheduled(cron = "${cactus.loja.carrinho.lembrete-cron:0 */10 * * * *}")
    @Transactional
    public int registrarLembretes() {
        int registrados = 0;
        for (Carrinho c : carrinhoRepository.buscarParaLembrete(Instant.now().minus(janelaHoras, ChronoUnit.HOURS))) {
            if (c.getItens().isEmpty()) {
                continue;
            }
            var config = configuracaoService.da(c.getLojaId());
            if (!config.isEmailCarrinhoAbandonado()) {
                continue;
            }
            if (!podeEnviar(c)) {
                continue;
            }
            var loja = lojaRepository.findById(c.getLojaId()).orElse(null);
            String lojaUrl = loja == null ? urlVitrine : urlVitrine.replace("{subdominio}", loja.getSubdominio());
            var marca = new EmailHtml.Marca(loja == null ? "Loja" : loja.getNome(), loja == null ? null : loja.getCorPrimaria(), lojaUrl);
            var variaveis = java.util.Map.of("loja", loja == null ? "Loja" : loja.getNome());
            var modelo = modeloRepository.findByLojaIdAndEvento(c.getLojaId(), EventoNotificacao.CARRINHO_ABANDONADO);
            String assunto = br.com.cactusdigital.erp.loja.notificacao.ModeloEmail.assunto(EventoNotificacao.CARRINHO_ABANDONADO,
                    modelo.map(m -> m.getAssunto()).orElse(null), variaveis);
            var email = EmailHtml.novo(marca, "Você esqueceu itens no carrinho", "Volte quando quiser: o estoque não fica reservado.");
            br.com.cactusdigital.erp.loja.notificacao.ModeloEmail.paragrafos(EventoNotificacao.CARRINHO_ABANDONADO,
                    modelo.map(m -> m.getTexto()).orElse(null), variaveis).forEach(email::paragrafo);
            email.itens(c.getItens().stream().map((ItemCarrinho i) -> new EmailHtml.Item(
                            i.getVarianteProdutoLoja().getProdutoLoja().getNome(),
                            i.getQuantidade().stripTrailingZeros().toPlainString(),
                            Moeda.reais(i.getPrecoUnitario().multiply(i.getQuantidade())))).toList())
                    .botao(lojaUrl + "/carrinho/recuperar?t=" + c.getLembreteToken(), "Voltar ao meu carrinho");
            if (config.getEmailAssinatura() != null) {
                email.paragrafo(config.getEmailAssinatura());
            }
            email.rodape("Você recebeu este e-mail porque pediu para ser lembrado do seu carrinho nesta loja.",
                    lojaUrl + "/descadastrar?t=" + c.getLembreteToken(), "Não quero mais receber lembretes");
            String html = email.construir();
            try {
                notificacaoRepository.saveAndFlush(NotificacaoLoja.builder()
                        .carrinhoId(c.getId())
                        .evento(EventoNotificacao.CARRINHO_ABANDONADO)
                        .destinatario(c.getEmail())
                        .assunto(assunto)
                        .corpo(html)
                        .build());
                registrados++;
            } catch (DataIntegrityViolationException jaRegistrado) {
                // outra instância registrou primeiro: idempotente
            }
        }
        return registrados;
    }

    private boolean podeEnviar(Carrinho c) {
        Instant agora = Instant.now();
        return carrinhoRepository.descadastros(c.getLojaId(), c.getEmail()) == 0
                && carrinhoRepository.comprasDesde(c.getLojaId(), c.getEmail(), c.getDataCriacao()) == 0
                && carrinhoRepository.lembretesDesde(c.getLojaId(), c.getEmail(), agora.minus(1, ChronoUnit.DAYS)) < maxPorDia
                && carrinhoRepository.lembretesDesde(c.getLojaId(), c.getEmail(), agora.minus(7, ChronoUnit.DAYS)) < maxPorSemana;
    }
}
