package br.com.cactusdigital.erp.compras.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.*;
import lombok.experimental.SuperBuilder;

/**
 * Link para o fornecedor responder a própria cotação sem login. Sem filtro de empresa: só é alcançado pelo token
 * (público) ou depois de o {@link FornecedorCotacao}, que é filtrado, ter sido carregado.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Entity
@Table(name = "cotacao_link")
public class CotacaoLink extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "fornecedor_cotacao_id", nullable = false)
    private FornecedorCotacao fornecedorCotacao;

    @Column(name = "token_hash", nullable = false, length = 64, columnDefinition = "char(64)")
    private String tokenHash;

    @Column(name = "expira_em", nullable = false)
    private Instant expiraEm;

    @Column(name = "revogado_em")
    private Instant revogadoEm;

    @Column(name = "respondido_em")
    private Instant respondidoEm;
}
