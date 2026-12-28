package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.agendamento.TarefaUnica;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.loja.config.EscopoLoja;
import br.com.cactusdigital.erp.loja.dto.PushCampanhaDtos;
import br.com.cactusdigital.erp.loja.entity.PushCampanha;
import br.com.cactusdigital.erp.loja.entity.PushDispositivo;
import br.com.cactusdigital.erp.loja.entity.PushLimite;
import br.com.cactusdigital.erp.loja.entity.PushNotificacao;
import br.com.cactusdigital.erp.loja.entity.SituacaoNotificacao;
import br.com.cactusdigital.erp.loja.entity.SituacaoPedido;
import br.com.cactusdigital.erp.loja.exception.LojaVirtualErrorCode;
import br.com.cactusdigital.erp.loja.repository.ClienteLojaRepository;
import br.com.cactusdigital.erp.loja.repository.LojaRepository;
import br.com.cactusdigital.erp.loja.repository.PushCampanhaRepository;
import br.com.cactusdigital.erp.loja.repository.PushDispositivoRepository;
import br.com.cactusdigital.erp.loja.repository.PushLimiteRepository;
import br.com.cactusdigital.erp.loja.repository.PushNotificacaoRepository;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Campanhas de push: segmento, agendamento, limites e métricas. Só aparelhos com consentimento recebem. */
@Service
@RequiredArgsConstructor
public class PushCampanhaService {

    private static final List<SituacaoPedido> NAO_COMPRA =
            List.of(SituacaoPedido.AGUARDANDO_PAGAMENTO, SituacaoPedido.CANCELADO);

    private final PushCampanhaRepository campanhas;
    private final PushLimiteRepository limites;
    private final PushDispositivoRepository dispositivos;
    private final PushNotificacaoRepository notificacoes;
    private final ClienteLojaRepository clientes;
    private final LojaRepository lojaRepository;
    private final EscopoLoja escopo;
    private final EntityManager em;

    @Value("${cactus.loja.push.fuso:America/Sao_Paulo}")
    private String fuso;

    @Transactional
    public PushCampanhaDtos.Campanha criar(Long lojaId, PushCampanhaDtos.Nova n) {
        exigirLoja(lojaId);
        validar(n);
        return resposta(campanhas.save(PushCampanha.builder().lojaId(lojaId).titulo(n.titulo()).texto(n.texto())
                .imagemUrl(n.imagemUrl()).destinoTipo(n.destinoTipo()).destinoId(n.destinoId()).segmento(n.segmento())
                .segmentoValor(n.segmentoValor()).situacao("AGENDADA")
                .agendadaPara(n.agendadaPara() == null ? Instant.now() : n.agendadaPara()).build()));
    }

    @Transactional(readOnly = true)
    public List<PushCampanhaDtos.Campanha> listar(Long lojaId) {
        exigirLoja(lojaId);
        return campanhas.findTop100ByLojaIdOrderByIdDesc(lojaId).stream().map(this::resposta).toList();
    }

    @Transactional
    public void cancelar(Long lojaId, Long id) {
        PushCampanha c = exigirCampanha(lojaId, id);
        if (!c.getSituacao().equals("AGENDADA")) {
            throw new BusinessException(LojaVirtualErrorCode.CAMPANHA_INVALIDA);
        }
        c.setSituacao("CANCELADA");
    }

    /** Envia só para os aparelhos (com consentimento) do comprador informado; não conta nas métricas nem nos limites. */
    @Transactional
    public int testar(Long lojaId, Long id, String email) {
        PushCampanha c = exigirCampanha(lojaId, id);
        var aparelhos = clientes.findByLojaIdAndEmail(lojaId, email.trim())
                .map(cliente -> dispositivos.findByLojaIdAndClienteLojaIdAndAtivoTrue(lojaId, cliente.getId()))
                .orElseGet(List::of).stream().filter(PushDispositivo::isAceitaMarketing).toList();
        aparelhos.forEach(d -> salvar(c, d, "T" + id + ":" + System.nanoTime(), null));
        return aparelhos.size();
    }

    @Transactional(readOnly = true)
    public PushCampanhaDtos.Limites limites(Long lojaId) {
        exigirLoja(lojaId);
        PushLimite l = limite(lojaId);
        return new PushCampanhaDtos.Limites(l.getPorDia(), l.getPorSemana(), l.getSilencioDe(), l.getSilencioAte());
    }

    @Transactional
    public PushCampanhaDtos.Limites salvarLimites(Long lojaId, PushCampanhaDtos.Limites r) {
        exigirLoja(lojaId);
        PushLimite l = limite(lojaId);
        l.setPorDia(r.porDia());
        l.setPorSemana(r.porSemana());
        l.setSilencioDe(r.silencioDe());
        l.setSilencioAte(r.silencioAte());
        limites.save(l);
        return r;
    }

    @TarefaUnica("push-campanha")
    @Scheduled(fixedDelayString = "${cactus.loja.push.campanha-delay-ms:60000}")
    @Transactional
    public void processarAgendadas() {
        processar(ZonedDateTime.now(ZoneId.of(fuso)));
    }

    /** Dispara as campanhas vencidas das lojas fora da janela de silêncio; as demais esperam. */
    @Transactional
    public void processar(ZonedDateTime agora) {
        for (PushCampanha c : campanhas.findBySituacaoAndAgendadaParaLessThanEqualOrderByIdAsc("AGENDADA", agora.toInstant())) {
            PushLimite l = limite(c.getLojaId());
            if (silencio(agora.getHour(), l.getSilencioDe(), l.getSilencioAte())) {
                continue;
            }
            Set<Long> alvo = segmento(c);
            int total = 0;
            Set<String> avaliados = new HashSet<>();
            Set<String> liberados = new HashSet<>();
            for (PushDispositivo d : dispositivos.findByLojaIdAndAtivoTrueAndAceitaMarketingTrue(c.getLojaId())) {
                if (alvo != null && !alvo.contains(d.getClienteLojaId())) {
                    continue;
                }
                // O limite é por comprador (ou por aparelho anônimo); vários aparelhos dele recebem a mesma campanha.
                String quem = d.getClienteLojaId() != null ? "c" + d.getClienteLojaId() : "d" + d.getId();
                if (avaliados.add(quem) && dentroDoLimite(d, l, agora.toInstant())) {
                    liberados.add(quem);
                }
                if (liberados.contains(quem)) {
                    salvar(c, d, "C" + c.getId(), c.getId());
                    total++;
                }
            }
            c.setSituacao("ENVIADA");
            c.setEnviadaEm(agora.toInstant());
            c.setDestinatarios(total);
        }
    }

    static boolean silencio(int hora, int de, int ate) {
        return de <= ate ? hora >= de && hora < ate : hora >= de || hora < ate;
    }

    /** O marketing (campanhas e automações) já recebido pelo comprador ainda cabe nos limites da loja? */
    boolean dentroDoLimite(PushDispositivo d, PushLimite l, Instant agora) {
        return recebidas(d, agora.minus(Duration.ofDays(1))) < l.getPorDia()
                && recebidas(d, agora.minus(Duration.ofDays(7))) < l.getPorSemana();
    }

    private long recebidas(PushDispositivo d, Instant desde) {
        String filtro = d.getClienteLojaId() != null ? "d.clienteLojaId = :quem" : "d.id = :quem";
        return em.createQuery("select count(distinct n.chave) from PushNotificacao n, PushDispositivo d "
                        + "where d.id = n.dispositivoId and n.dataCriacao > :desde "
                        + "and (n.campanhaId is not null or n.chave like 'A:%') and " + filtro, Long.class)
                .setParameter("desde", desde)
                .setParameter("quem", d.getClienteLojaId() != null ? d.getClienteLojaId() : d.getId())
                .getSingleResult();
    }

    private void salvar(PushCampanha c, PushDispositivo d, String chave, Long campanhaId) {
        notificacoes.save(PushNotificacao.builder().dispositivoId(d.getId()).campanhaId(campanhaId).chave(chave)
                .titulo(c.getTitulo()).texto(c.getTexto()).imagemUrl(c.getImagemUrl()).destinoTipo(c.getDestinoTipo())
                .destinoId(c.getDestinoId()).situacao(SituacaoNotificacao.PENDENTE).build());
    }

    /** Compradores do segmento; {@code null} = todos, inclusive aparelhos anônimos. */
    private Set<Long> segmento(PushCampanha c) {
        if (c.getSegmento().equals("TODOS")) {
            return null;
        }
        String base = "select p.clienteLoja.id from Pedido p where p.lojaId = :loja and p.situacao not in :fora";
        String valor = c.getSegmentoValor().trim();
        var jpql = switch (c.getSegmento()) {
            case "COMPRARAM" -> base + " and p.dataCriacao >= :v";
            case "INATIVOS" -> base + " group by p.clienteLoja.id having max(p.dataCriacao) < :v";
            case "TICKET_MEDIO" -> base + " group by p.clienteLoja.id having avg(p.valorTotal) >= :v";
            case "BAIRRO" -> base + " and p.bairroEntrega = :v";
            default -> "select p.clienteLoja.id from Pedido p join p.itens i, VarianteProdutoLoja x "
                    + "where p.lojaId = :loja and p.situacao not in :fora and x.id = i.varianteProdutoLojaId "
                    + "and x.produtoLoja.categoriaLoja.id = :v";
        };
        Object v = switch (c.getSegmento()) {
            case "COMPRARAM", "INATIVOS" -> Instant.now().minus(Duration.ofDays(Long.parseLong(valor)));
            case "TICKET_MEDIO" -> Double.valueOf(valor);
            case "CATEGORIA" -> Long.valueOf(valor);
            default -> valor;
        };
        return new HashSet<>(em.createQuery(jpql, Long.class).setParameter("loja", c.getLojaId())
                .setParameter("fora", NAO_COMPRA).setParameter("v", v).getResultList());
    }

    private void validar(PushCampanhaDtos.Nova n) {
        boolean ok = !(n.destinoId() == null && (n.destinoTipo().equals("PRODUTO") || n.destinoTipo().equals("CATEGORIA")));
        String v = n.segmentoValor() == null ? "" : n.segmentoValor().trim();
        ok &= switch (n.segmento()) {
            case "TODOS" -> true;
            case "BAIRRO" -> !v.isEmpty();
            case "TICKET_MEDIO" -> v.matches("\\d{1,7}(\\.\\d{1,2})?");
            default -> v.matches("\\d{1,9}");
        };
        if (!ok) {
            throw new BusinessException(LojaVirtualErrorCode.CAMPANHA_INVALIDA);
        }
    }

    /** Pedido atribuído: compra feita até 24 h depois de o comprador abrir a notificação. */
    private PushCampanhaDtos.Campanha resposta(PushCampanha c) {
        Object[] n = em.createQuery("select count(case when n.situacao = :enviada then 1 end), "
                        + "count(case when n.situacao = :falha then 1 end), count(n.lidaEm) "
                        + "from PushNotificacao n where n.campanhaId = :id", Object[].class)
                .setParameter("enviada", SituacaoNotificacao.ENVIADA).setParameter("falha", SituacaoNotificacao.FALHA)
                .setParameter("id", c.getId()).getSingleResult();
        Object[] pedidos = (Object[]) em.createNativeQuery("""
                SELECT COUNT(*), COALESCE(SUM(p.valor_total), 0) FROM pedido p
                WHERE p.loja_id = :loja AND p.situacao NOT IN ('AGUARDANDO_PAGAMENTO', 'CANCELADO') AND EXISTS (
                    SELECT 1 FROM push_notificacao n JOIN push_dispositivo d ON d.id = n.dispositivo_id
                    WHERE n.campanha_id = :id AND d.cliente_loja_id = p.cliente_loja_id AND n.lida_em IS NOT NULL
                      AND p.data_criacao BETWEEN n.lida_em AND n.lida_em + INTERVAL 24 HOUR)
                """).setParameter("loja", c.getLojaId()).setParameter("id", c.getId()).getSingleResult();
        long descadastros = c.getEnviadaEm() == null ? 0 : em.createQuery("select count(distinct d.id) from PushNotificacao n, "
                        + "PushDispositivo d where d.id = n.dispositivoId and n.campanhaId = :id and d.revogadoEm > :em", Long.class)
                .setParameter("id", c.getId()).setParameter("em", c.getEnviadaEm()).getSingleResult();
        return new PushCampanhaDtos.Campanha(c.getId(), c.getTitulo(), c.getTexto(), c.getDestinoTipo(), c.getDestinoId(),
                c.getSegmento(), c.getSegmentoValor(), c.getAgendadaPara(), c.getSituacao(), c.getEnviadaEm(), c.getDestinatarios(),
                (Long) n[0], (Long) n[1], (Long) n[2], ((Number) pedidos[0]).longValue(), (BigDecimal) pedidos[1], descadastros);
    }

    PushLimite limite(Long lojaId) {
        return limites.findByLojaId(lojaId).orElseGet(() ->
                PushLimite.builder().lojaId(lojaId).porDia(1).porSemana(3).silencioDe(21).silencioAte(9).build());
    }

    private PushCampanha exigirCampanha(Long lojaId, Long id) {
        exigirLoja(lojaId);
        return campanhas.findById(id).filter(c -> c.getLojaId().equals(lojaId))
                .orElseThrow(() -> NotFoundException.of("Campanha", id));
    }

    private void exigirLoja(Long lojaId) {
        if (!lojaRepository.existsById(lojaId)) {
            throw NotFoundException.of("Loja", lojaId);
        }
        escopo.exigir(lojaId);
    }
}
