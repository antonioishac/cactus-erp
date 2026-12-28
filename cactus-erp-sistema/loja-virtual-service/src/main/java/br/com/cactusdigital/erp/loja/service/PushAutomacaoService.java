package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.agendamento.TarefaUnica;
import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.loja.config.EscopoLoja;
import br.com.cactusdigital.erp.loja.dto.PushCampanhaDtos;
import br.com.cactusdigital.erp.loja.entity.*;
import br.com.cactusdigital.erp.loja.repository.LojaRepository;
import br.com.cactusdigital.erp.loja.repository.PushAutomacaoRepository;
import br.com.cactusdigital.erp.loja.repository.PushDispositivoRepository;
import br.com.cactusdigital.erp.loja.repository.PushNotificacaoRepository;
import jakarta.persistence.EntityManager;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Arrays;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Automações de push (desligadas por padrão). São marketing: exigem consentimento, respeitam os limites da loja e a
 * janela de silêncio. Cada ocorrência tem uma chave fixa, então sai uma vez só por aparelho.
 */
@Service
@RequiredArgsConstructor
public class PushAutomacaoService {

    private static final String SITUACAO = "br.com.cactusdigital.erp.loja.entity.SituacaoPedido.";
    private static final String NAO_COMPRA = "(" + SITUACAO + "AGUARDANDO_PAGAMENTO, " + SITUACAO + "CANCELADO)";

    private final PushAutomacaoRepository automacoes;
    private final PushDispositivoRepository dispositivos;
    private final PushNotificacaoRepository notificacoes;
    private final PushCampanhaService campanhas;
    private final LojaRepository lojaRepository;
    private final EscopoLoja escopo;
    private final EntityManager em;

    @Value("${cactus.loja.push.fuso:America/Sao_Paulo}")
    private String fuso;

    /** Ocorrência a avisar; {@code clienteId} nulo = todos os aparelhos com consentimento. */
    private record Alvo(Long clienteId, String chave, String destinoTipo, Long destinoId) {}

    @Transactional(readOnly = true)
    public List<PushCampanhaDtos.Automacao> listar(Long lojaId) {
        exigirLoja(lojaId);
        var salvas = automacoes.findByLojaId(lojaId);
        return Arrays.stream(TipoAutomacaoPush.values())
                .map(t -> resposta(salvas.stream().filter(a -> a.getTipo() == t).findFirst().orElseGet(() -> padrao(lojaId, t))))
                .toList();
    }

    @Transactional
    public PushCampanhaDtos.Automacao salvar(Long lojaId, TipoAutomacaoPush tipo, PushCampanhaDtos.ConfigAutomacao r) {
        exigirLoja(lojaId);
        PushAutomacao a = automacoes.findByLojaIdAndTipo(lojaId, tipo).orElseGet(() -> padrao(lojaId, tipo));
        a.setAtiva(r.ativa());
        a.setTitulo(r.titulo().trim());
        a.setTexto(r.texto().trim());
        a.setPrazo(r.prazo());
        return resposta(automacoes.save(a));
    }

    @TarefaUnica("push-automacao")
    @Scheduled(fixedDelayString = "${cactus.loja.push.automacao-delay-ms:300000}")
    @Transactional
    public void processarAgendadas() {
        processar(ZonedDateTime.now(ZoneId.of(fuso)));
    }

    @Transactional
    public void processar(ZonedDateTime agora) {
        for (PushAutomacao a : automacoes.findByAtivaTrueOrderByLojaIdAscIdAsc()) {
            boolean lojaNoAr = lojaRepository.findById(a.getLojaId())
                    .filter(l -> l.getSituacao() == Situacao.ATIVO && l.getSituacaoAssinatura() == SituacaoAssinatura.ATIVA)
                    .isPresent();
            PushLimite limite = campanhas.limite(a.getLojaId());
            if (lojaNoAr && !PushCampanhaService.silencio(agora.getHour(), limite.getSilencioDe(), limite.getSilencioAte())) {
                alvos(a, agora).forEach(alvo -> avisar(a, alvo, limite, agora.toInstant()));
            }
        }
    }

    private void avisar(PushAutomacao a, Alvo alvo, PushLimite limite, Instant agora) {
        var aparelhos = alvo.clienteId() == null
                ? dispositivos.findByLojaIdAndAtivoTrueAndAceitaMarketingTrue(a.getLojaId())
                : dispositivos.findByLojaIdAndClienteLojaIdAndAtivoTrue(a.getLojaId(), alvo.clienteId()).stream()
                        .filter(PushDispositivo::isAceitaMarketing).toList();
        // O limite é avaliado antes de gravar: os aparelhos do mesmo comprador recebem juntos.
        var liberados = aparelhos.stream()
                .filter(d -> !notificacoes.existsByDispositivoIdAndChave(d.getId(), alvo.chave()))
                .filter(d -> campanhas.dentroDoLimite(d, limite, agora))
                .toList();
        liberados.forEach(d -> notificacoes.save(PushNotificacao.builder().dispositivoId(d.getId()).chave(alvo.chave())
                .titulo(a.getTitulo()).texto(a.getTexto()).destinoTipo(alvo.destinoTipo()).destinoId(alvo.destinoId())
                .situacao(SituacaoNotificacao.PENDENTE).build()));
    }

    /** Janelas fechadas nos dois lados: ligar a automação não dispara avisos sobre o histórico antigo. */
    private List<Alvo> alvos(PushAutomacao a, ZonedDateTime agora) {
        Instant t = agora.toInstant();
        Instant horas = t.minus(Duration.ofHours(a.getPrazo()));
        Instant dias = t.minus(Duration.ofDays(a.getPrazo()));
        String prefixo = a.getTipo().prefixo();
        return switch (a.getTipo()) {
            case CARRINHO_ABANDONADO -> linhas("""
                    select cl.id, c.id from Carrinho c join c.itens i, ClienteLoja cl
                    where c.lojaId = :loja and cl.lojaId = :loja and cl.email = c.email
                      and c.situacao <> br.com.cactusdigital.erp.loja.entity.SituacaoCarrinho.FINALIZADO
                      and not exists (select 1 from Pedido p where p.clienteLoja = cl and p.dataCriacao > i.dataAtualizacao)
                    group by cl.id, c.id having max(i.dataAtualizacao) < :ate and max(i.dataAtualizacao) >= :de
                    """, a, horas.minus(Duration.ofHours(48)), horas)
                    .stream().map(o -> new Alvo(id(o[0]), prefixo + o[1], "NENHUM", null)).toList();
            case INATIVO -> linhas("""
                    select p.clienteLoja.id, max(p.id) from Pedido p where p.lojaId = :loja and p.situacao not in %s
                    group by p.clienteLoja.id having max(p.dataCriacao) < :ate and max(p.dataCriacao) >= :de
                    """.formatted(NAO_COMPRA), a, dias.minus(Duration.ofDays(30)), dias)
                    .stream().map(o -> new Alvo(id(o[0]), prefixo + o[1], "PROMOCAO", null)).toList();
            case BOAS_VINDAS -> linhas("""
                    select p.clienteLoja.id, min(p.id) from Pedido p where p.lojaId = :loja and p.situacao not in %s
                    group by p.clienteLoja.id having count(p) = 1 and min(p.dataCriacao) < :ate and min(p.dataCriacao) >= :de
                    """.formatted(NAO_COMPRA), a, horas.minus(Duration.ofHours(72)), horas)
                    .stream().map(o -> new Alvo(id(o[0]), prefixo + o[0], "NENHUM", null)).toList();
            case AVALIACAO -> linhas("""
                    select p.clienteLoja.id, p.id from Pedido p
                    where p.lojaId = :loja and p.situacao = br.com.cactusdigital.erp.loja.entity.SituacaoPedido.ENTREGUE
                      and p.dataEntrega < :ate and p.dataEntrega >= :de
                      and not exists (select 1 from AvaliacaoProduto v where v.pedidoId = p.id)
                    """, a, horas.minus(Duration.ofHours(72)), horas)
                    .stream().map(o -> new Alvo(id(o[0]), prefixo + o[1], "PEDIDO", id(o[1]))).toList();
            case CUPOM_VENCENDO -> em.createQuery("""
                    select c.id from CupomLoja c where c.lojaId = :loja and c.situacao = :ativo
                      and c.validoAte between :hoje and :fim and (c.usosMaximos is null or c.usosRealizados < c.usosMaximos)
                    """, Long.class)
                    .setParameter("loja", a.getLojaId()).setParameter("ativo", Situacao.ATIVO)
                    .setParameter("hoje", agora.toLocalDate()).setParameter("fim", agora.toLocalDate().plusDays(a.getPrazo()))
                    .getResultList().stream().map(c -> new Alvo(null, prefixo + c, "CUPOM", c)).toList();
        };
    }

    private List<Object[]> linhas(String jpql, PushAutomacao a, Instant de, Instant ate) {
        return em.createQuery(jpql, Object[].class)
                .setParameter("loja", a.getLojaId()).setParameter("de", de).setParameter("ate", ate).getResultList();
    }

    private static Long id(Object o) {
        return ((Number) o).longValue();
    }

    private PushCampanhaDtos.Automacao resposta(PushAutomacao a) {
        Object[] n = em.createQuery("select count(case when n.situacao = :enviada then 1 end), count(n.lidaEm) "
                        + "from PushNotificacao n, PushDispositivo d where d.id = n.dispositivoId and d.lojaId = :loja "
                        + "and n.chave like :chave", Object[].class)
                .setParameter("enviada", SituacaoNotificacao.ENVIADA).setParameter("loja", a.getLojaId())
                .setParameter("chave", a.getTipo().prefixo() + "%").getSingleResult();
        return new PushCampanhaDtos.Automacao(a.getTipo(), a.isAtiva(), a.getTitulo(), a.getTexto(), a.getPrazo(),
                (Long) n[0], (Long) n[1]);
    }

    private static PushAutomacao padrao(Long lojaId, TipoAutomacaoPush t) {
        return PushAutomacao.builder().lojaId(lojaId).tipo(t).titulo(t.getTitulo()).texto(t.getTexto()).prazo(t.getPrazo()).build();
    }

    private void exigirLoja(Long lojaId) {
        if (!lojaRepository.existsById(lojaId)) {
            throw NotFoundException.of("Loja", lojaId);
        }
        escopo.exigir(lojaId);
    }
}
