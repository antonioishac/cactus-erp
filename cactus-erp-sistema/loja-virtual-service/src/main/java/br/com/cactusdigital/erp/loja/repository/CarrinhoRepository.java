package br.com.cactusdigital.erp.loja.repository;

import br.com.cactusdigital.erp.loja.entity.Carrinho;
import br.com.cactusdigital.erp.loja.entity.SituacaoCarrinho;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CarrinhoRepository extends JpaRepository<Carrinho, Long> {

    Optional<Carrinho> findByToken(String token);

    /** Candidatos ao lembrete: abandonados recentemente, com e-mail e ainda sem aviso. */
    @org.springframework.data.jpa.repository.Query("""
            SELECT c FROM Carrinho c
            WHERE c.situacao = br.com.cactusdigital.erp.loja.entity.SituacaoCarrinho.ABANDONADO
              AND c.email IS NOT NULL AND c.dataAtualizacao >= :desde
              AND NOT EXISTS (SELECT 1 FROM NotificacaoLoja n WHERE n.carrinhoId = c.id
                              AND n.evento = br.com.cactusdigital.erp.loja.entity.EventoNotificacao.CARRINHO_ABANDONADO)
            """)
    List<Carrinho> buscarParaLembrete(@org.springframework.data.repository.query.Param("desde") Instant desde);

    /** Usado por {@code CarrinhoExpiracaoService} pra achar carrinho abandonado por inatividade (aba fechada sem aviso, sem chamar {@code /abandonar} explicitamente). */
    List<Carrinho> findBySituacaoAndDataAtualizacaoBefore(SituacaoCarrinho situacao, Instant limite);

    /** Carrinhos abandonados guardam só o e-mail do comprador. */
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query("UPDATE Carrinho c SET c.email = NULL WHERE c.lojaId = :lojaId AND c.email = :email")
    int esquecerEmail(@org.springframework.data.repository.query.Param("lojaId") Long lojaId,
            @org.springframework.data.repository.query.Param("email") String email);
}
