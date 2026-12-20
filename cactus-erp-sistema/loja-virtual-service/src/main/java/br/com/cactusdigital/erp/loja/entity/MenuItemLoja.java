package br.com.cactusdigital.erp.loja.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import br.com.cactusdigital.erp.common.domain.Situacao;
import jakarta.persistence.*;
import java.math.BigDecimal;
import lombok.*;
import lombok.experimental.SuperBuilder;

/** Link do menu do cabeçalho ou do rodapé da vitrine. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Entity
@Table(name = "loja_menu_item")
public class MenuItemLoja extends BaseEntity {

    @Column(name = "loja_id", nullable = false)
    private Long lojaId;

    @Enumerated(EnumType.STRING)
    @Column(name = "posicao", nullable = false)
    private PosicaoMenu posicao;

    @Column(name = "rotulo", nullable = false, length = 60)
    private String rotulo;

    @Column(name = "url", nullable = false, length = 300)
    private String url;

    @Builder.Default
    @Column(name = "ordem", nullable = false)
    private int ordem = 0;

    @Builder.Default
    @Column(name = "situacao", nullable = false)
    private Situacao situacao = Situacao.ATIVO;

}
