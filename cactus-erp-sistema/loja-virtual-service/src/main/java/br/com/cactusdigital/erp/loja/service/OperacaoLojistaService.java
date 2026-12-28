package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.loja.config.EscopoLoja;
import br.com.cactusdigital.erp.loja.dto.LojaAdminDto.AjusteEstoque;
import br.com.cactusdigital.erp.loja.dto.LojaAdminDto.CarrinhoAbandonadoResumo;
import br.com.cactusdigital.erp.loja.dto.LojaAdminDto.ClienteResumo;
import br.com.cactusdigital.erp.loja.dto.LojaAdminDto.EstoqueLinha;
import br.com.cactusdigital.erp.loja.exception.LojaVirtualErrorCode;
import br.com.cactusdigital.erp.loja.repository.VarianteProdutoLojaRepository;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Listas operacionais do lojista: clientes, carrinhos abandonados e estoque (consultas paginadas por loja). */
@Service
@RequiredArgsConstructor
public class OperacaoLojistaService {

    private final EntityManager em;
    private final EscopoLoja escopo;
    private final VarianteProdutoLojaRepository variantes;
    private final br.com.cactusdigital.erp.loja.repository.CarrinhoRepository carrinhos;

    @Transactional(readOnly = true)
    public Page<ClienteResumo> clientes(Long lojaId, String q, Pageable pageable) {
        escopo.exigir(lojaId);
        String filtro = q == null || q.isBlank() ? null : "%" + q.trim().toLowerCase() + "%";
        String where = "c.lojaId = :loja AND (:q IS NULL OR lower(c.nome) LIKE :q OR lower(c.email) LIKE :q)";
        long total = em.createQuery("SELECT count(c) FROM ClienteLoja c WHERE " + where, Long.class)
                .setParameter("loja", lojaId).setParameter("q", filtro).getSingleResult();
        List<Object[]> linhas = em.createQuery("""
                SELECT c.id, c.nome, c.email, c.telefone, c.dataCriacao,
                       (SELECT count(p) FROM Pedido p WHERE p.clienteLoja = c AND p.situacao NOT IN (br.com.cactusdigital.erp.loja.entity.SituacaoPedido.CANCELADO)),
                       (SELECT coalesce(sum(p.valorTotal), 0) FROM Pedido p WHERE p.clienteLoja = c AND p.situacao NOT IN (br.com.cactusdigital.erp.loja.entity.SituacaoPedido.CANCELADO, br.com.cactusdigital.erp.loja.entity.SituacaoPedido.AGUARDANDO_PAGAMENTO)),
                       (SELECT max(p.dataCriacao) FROM Pedido p WHERE p.clienteLoja = c)
                FROM ClienteLoja c WHERE """ + " " + where + " ORDER BY c.dataCriacao DESC, c.id DESC", Object[].class)
                .setParameter("loja", lojaId).setParameter("q", filtro)
                .setFirstResult((int) pageable.getOffset()).setMaxResults(pageable.getPageSize()).getResultList();
        return new PageImpl<>(linhas.stream().map(l -> new ClienteResumo((Long) l[0], (String) l[1], (String) l[2], (String) l[3],
                ((Number) l[5]).longValue(), (BigDecimal) l[6], (Instant) l[7], (Instant) l[4])).toList(), pageable, total);
    }

    @Transactional(readOnly = true)
    public Page<CarrinhoAbandonadoResumo> carrinhosAbandonados(Long lojaId, Pageable pageable) {
        escopo.exigir(lojaId);
        String where = "c.lojaId = :loja AND c.situacao = br.com.cactusdigital.erp.loja.entity.SituacaoCarrinho.ABANDONADO";
        long total = em.createQuery("SELECT count(c) FROM Carrinho c WHERE " + where, Long.class).setParameter("loja", lojaId).getSingleResult();
        List<Object[]> linhas = em.createQuery("""
                SELECT c.id, c.email, c.dataAtualizacao,
                       (SELECT count(i) FROM ItemCarrinho i WHERE i.carrinho = c),
                       (SELECT coalesce(sum(i.quantidade * i.precoUnitario), 0) FROM ItemCarrinho i WHERE i.carrinho = c),
                       (SELECT count(n) FROM NotificacaoLoja n WHERE n.carrinhoId = c.id AND n.evento = br.com.cactusdigital.erp.loja.entity.EventoNotificacao.CARRINHO_ABANDONADO),
                       c.lembreteConsentimentoEm
                FROM Carrinho c WHERE """ + " " + where + " ORDER BY c.dataAtualizacao DESC", Object[].class)
                .setParameter("loja", lojaId).setFirstResult((int) pageable.getOffset()).setMaxResults(pageable.getPageSize()).getResultList();
        return new PageImpl<>(linhas.stream().map(l -> new CarrinhoAbandonadoResumo((Long) l[0], (String) l[1], ((Number) l[3]).intValue(),
                (BigDecimal) l[4], ((Number) l[5]).longValue() > 0, (Instant) l[2],
                situacaoLembrete(lojaId, (String) l[1], ((Number) l[5]).longValue() > 0, l[6] != null))).filter(c -> c.itens() > 0).toList(), pageable, total);
    }

    private String situacaoLembrete(Long lojaId, String email, boolean enviado, boolean consentiu) {
        if (enviado) {
            return "ENVIADO";
        }
        if (email == null || !consentiu) {
            return "SEM_CONSENTIMENTO";
        }
        return carrinhos.descadastros(lojaId, email) > 0 ? "DESCADASTRADO" : "PENDENTE";
    }

    @Transactional(readOnly = true)
    public Page<EstoqueLinha> estoque(Long lojaId, String q, boolean apenasBaixo, BigDecimal limiteBaixo, Pageable pageable) {
        escopo.exigir(lojaId);
        String filtro = q == null || q.isBlank() ? null : "%" + q.trim().toLowerCase() + "%";
        String where = "p.lojaId = :loja AND (:q IS NULL OR lower(p.nome) LIKE :q OR lower(v.sku) LIKE :q) "
                + "AND (:baixo = false OR (v.estoqueQuantidade - v.estoqueReservado) <= :limite)";
        long total = em.createQuery("SELECT count(v) FROM VarianteProdutoLoja v JOIN v.produtoLoja p WHERE " + where, Long.class)
                .setParameter("loja", lojaId).setParameter("q", filtro).setParameter("baixo", apenasBaixo).setParameter("limite", limiteBaixo).getSingleResult();
        List<Object[]> linhas = em.createQuery("SELECT v.id, p.id, p.nome, v.sku, v.estoqueQuantidade, v.estoqueReservado, v.situacao "
                + "FROM VarianteProdutoLoja v JOIN v.produtoLoja p WHERE " + where + " ORDER BY (v.estoqueQuantidade - v.estoqueReservado) ASC, p.nome ASC", Object[].class)
                .setParameter("loja", lojaId).setParameter("q", filtro).setParameter("baixo", apenasBaixo).setParameter("limite", limiteBaixo)
                .setFirstResult((int) pageable.getOffset()).setMaxResults(pageable.getPageSize()).getResultList();
        return new PageImpl<>(linhas.stream().map(l -> new EstoqueLinha((Long) l[0], (Long) l[1], (String) l[2], (String) l[3],
                (BigDecimal) l[4], (BigDecimal) l[5], ((BigDecimal) l[4]).subtract((BigDecimal) l[5]),
                (br.com.cactusdigital.erp.common.domain.Situacao) l[6])).toList(), pageable, total);
    }

    /** Ajuste rápido do saldo, com lock; nunca abaixo do reservado por carrinhos e pedidos em aberto. */
    @Transactional
    public EstoqueLinha ajustarEstoque(Long varianteId, AjusteEstoque ajuste) {
        var v = variantes.buscarParaAtualizarEstoque(varianteId).orElseThrow(() -> NotFoundException.of("Variante", varianteId));
        escopo.exigir(v.getProdutoLoja().getLojaId());
        if (ajuste.quantidade().compareTo(v.getEstoqueReservado()) < 0) {
            throw new BusinessException(LojaVirtualErrorCode.ESTOQUE_MENOR_QUE_RESERVADO);
        }
        v.setEstoqueQuantidade(ajuste.quantidade());
        return new EstoqueLinha(v.getId(), v.getProdutoLoja().getId(), v.getProdutoLoja().getNome(), v.getSku(), v.getEstoqueQuantidade(),
                v.getEstoqueReservado(), v.getEstoqueDisponivel(), v.getSituacao());
    }
}
