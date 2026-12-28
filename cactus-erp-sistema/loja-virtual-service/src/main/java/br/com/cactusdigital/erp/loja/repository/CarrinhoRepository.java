package br.com.cactusdigital.erp.loja.repository;

import br.com.cactusdigital.erp.loja.entity.Carrinho;
import br.com.cactusdigital.erp.loja.entity.SituacaoCarrinho;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CarrinhoRepository extends JpaRepository<Carrinho, Long> {

    Optional<Carrinho> findByToken(String token);

    /** Candidatos ao lembrete: abandonados recentemente, com e-mail consentido e ainda sem aviso. */
    @org.springframework.data.jpa.repository.Query("""
            SELECT c FROM Carrinho c
            WHERE c.situacao = br.com.cactusdigital.erp.loja.entity.SituacaoCarrinho.ABANDONADO
              AND c.email IS NOT NULL AND c.lembreteConsentimentoEm IS NOT NULL AND c.dataAtualizacao >= :desde
              AND NOT EXISTS (SELECT 1 FROM NotificacaoLoja n WHERE n.carrinhoId = c.id
                              AND n.evento = br.com.cactusdigital.erp.loja.entity.EventoNotificacao.CARRINHO_ABANDONADO)
            """)
    List<Carrinho> buscarParaLembrete(@org.springframework.data.repository.query.Param("desde") Instant desde);

    /** Travado: dois cliques no link do e-mail não podem reservar o estoque duas vezes. */
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    Optional<Carrinho> findByLembreteToken(String lembreteToken);

    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query(value = """
            INSERT IGNORE INTO carrinho_email_descadastro (loja_id, email_hash, data_criacao)
            VALUES (:lojaId, SHA2(:email, 256), NOW(6))
            """, nativeQuery = true)
    void descadastrar(@org.springframework.data.repository.query.Param("lojaId") Long lojaId,
            @org.springframework.data.repository.query.Param("email") String email);

    @org.springframework.data.jpa.repository.Query(value = """
            SELECT COUNT(*) FROM carrinho_email_descadastro WHERE loja_id = :lojaId AND email_hash = SHA2(:email, 256)
            """, nativeQuery = true)
    long descadastros(@org.springframework.data.repository.query.Param("lojaId") Long lojaId,
            @org.springframework.data.repository.query.Param("email") String email);

    /** Lembretes já registrados para este e-mail nesta loja (limite de envio). */
    @org.springframework.data.jpa.repository.Query("""
            SELECT COUNT(n) FROM NotificacaoLoja n, Carrinho c
            WHERE c.id = n.carrinhoId AND c.lojaId = :lojaId AND n.destinatario = :email AND n.dataCriacao >= :desde
              AND n.evento = br.com.cactusdigital.erp.loja.entity.EventoNotificacao.CARRINHO_ABANDONADO
            """)
    long lembretesDesde(@org.springframework.data.repository.query.Param("lojaId") Long lojaId,
            @org.springframework.data.repository.query.Param("email") String email,
            @org.springframework.data.repository.query.Param("desde") Instant desde);

    @org.springframework.data.jpa.repository.Query("""
            SELECT COUNT(p) FROM Pedido p WHERE p.lojaId = :lojaId AND p.clienteLoja.email = :email AND p.dataCriacao >= :desde
              AND p.situacao <> br.com.cactusdigital.erp.loja.entity.SituacaoPedido.CANCELADO
            """)
    long comprasDesde(@org.springframework.data.repository.query.Param("lojaId") Long lojaId,
            @org.springframework.data.repository.query.Param("email") String email,
            @org.springframework.data.repository.query.Param("desde") Instant desde);

    /** Lembretes ainda na fila para quem pediu para não receber. */
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query("""
            UPDATE NotificacaoLoja n SET n.situacao = br.com.cactusdigital.erp.loja.entity.SituacaoNotificacao.FALHA,
                   n.ultimoErro = 'Descadastrado pelo destinatário'
            WHERE n.situacao = br.com.cactusdigital.erp.loja.entity.SituacaoNotificacao.PENDENTE
              AND n.evento = br.com.cactusdigital.erp.loja.entity.EventoNotificacao.CARRINHO_ABANDONADO
              AND n.destinatario = :email
              AND n.carrinhoId IN (SELECT c.id FROM Carrinho c WHERE c.lojaId = :lojaId)
            """)
    void cancelarLembretesPendentes(@org.springframework.data.repository.query.Param("lojaId") Long lojaId,
            @org.springframework.data.repository.query.Param("email") String email);

    /** Usado por {@code CarrinhoExpiracaoService} pra achar carrinho abandonado por inatividade (aba fechada sem aviso, sem chamar {@code /abandonar} explicitamente). */
    List<Carrinho> findBySituacaoAndDataAtualizacaoBefore(SituacaoCarrinho situacao, Instant limite);

    /** Carrinhos abandonados guardam só o e-mail do comprador. */
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query("UPDATE Carrinho c SET c.email = NULL WHERE c.lojaId = :lojaId AND c.email = :email")
    int esquecerEmail(@org.springframework.data.repository.query.Param("lojaId") Long lojaId,
            @org.springframework.data.repository.query.Param("email") String email);
}
