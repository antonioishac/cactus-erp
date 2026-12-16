package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.text.Moeda;
import br.com.cactusdigital.erp.loja.entity.EventoNotificacao;
import br.com.cactusdigital.erp.loja.entity.Loja;
import br.com.cactusdigital.erp.loja.entity.MensalidadeLoja;
import br.com.cactusdigital.erp.loja.entity.NotificacaoLoja;
import br.com.cactusdigital.erp.loja.entity.SituacaoMensalidade;
import br.com.cactusdigital.erp.loja.repository.LojaRepository;
import br.com.cactusdigital.erp.loja.repository.MensalidadeLojaRepository;
import br.com.cactusdigital.erp.loja.repository.NotificacaoLojaRepository;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Avisa o lojista, no e-mail de contato da loja, quando a mensalidade é gerada e quando vence sem pagamento. Entra na
 * mesma fila (outbox) dos avisos de pedido; o envio real depende do SMTP configurado. Um aviso por mensalidade e evento.
 */
@Service
@RequiredArgsConstructor
public class MensalidadeAvisoService {

    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final NotificacaoLojaRepository notificacaoRepository;
    private final MensalidadeLojaRepository mensalidadeRepository;
    private final LojaRepository lojaRepository;

    /** Registra o aviso; sem e-mail de contato na loja ou já avisado, não faz nada. */
    @Transactional
    public void registrar(MensalidadeLoja m, Loja loja, EventoNotificacao evento) {
        String email = loja.getEmailContato();
        if (email == null || email.isBlank() || notificacaoRepository.existsByMensalidadeIdAndEvento(m.getId(), evento)) {
            return;
        }
        boolean vencida = evento == EventoNotificacao.MENSALIDADE_VENCIDA;
        String competencia = m.getCompetencia().substring(5) + "/" + m.getCompetencia().substring(0, 4);
        String assunto = (vencida ? "Mensalidade em atraso — " : "Mensalidade disponível — ") + competencia;
        String corpo = "Olá, " + loja.getNome() + "!\n\nMensalidade do plano " + m.getPlano() + " referente a " + competencia
                + ": " + Moeda.reais(m.getValor()) + ", vencimento em " + m.getVencimento().format(DATA) + "."
                + (vencida ? "\nO pagamento ainda não foi identificado; regularize para evitar a suspensão da loja." : "")
                + "\n\nCactus Digital";
        notificacaoRepository.save(NotificacaoLoja.builder().mensalidadeId(m.getId()).evento(evento)
                .destinatario(email).assunto(assunto).corpo(corpo).build());
    }

    /** Avisa as mensalidades abertas já vencidas ainda não avisadas; devolve quantos avisos foram criados. */
    @Transactional
    public int avisarVencidas(LocalDate hoje) {
        int avisos = 0;
        for (MensalidadeLoja m : mensalidadeRepository.findBySituacaoCobrancaAndVencimentoBefore(SituacaoMensalidade.ABERTA, hoje)) {
            if (notificacaoRepository.existsByMensalidadeIdAndEvento(m.getId(), EventoNotificacao.MENSALIDADE_VENCIDA)) {
                continue;
            }
            Loja loja = lojaRepository.findById(m.getLojaId()).orElse(null);
            if (loja != null && loja.getSituacao() == br.com.cactusdigital.erp.common.domain.Situacao.ATIVO
                    && loja.getSituacaoAssinatura() == br.com.cactusdigital.erp.loja.entity.SituacaoAssinatura.ATIVA) {
                registrar(m, loja, EventoNotificacao.MENSALIDADE_VENCIDA);
                avisos++;
            }
        }
        return avisos;
    }
}
