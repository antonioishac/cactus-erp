package br.com.cactusdigital.erp.loja.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import br.com.cactusdigital.erp.common.domain.Situacao;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/** Banner/destaque da home de uma loja, com agendamento opcional (início/fim) e ordem manual. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Entity
@Table(name = "banner_loja")
public class BannerLoja extends BaseEntity {

    @Column(name = "loja_id", nullable = false)
    private Long lojaId;

    @Column(name = "titulo", nullable = false, length = 120)
    private String titulo;

    @Column(name = "subtitulo", length = 200)
    private String subtitulo;

    @Column(name = "texto_botao", length = 40)
    private String textoBotao;

    @Column(name = "link", length = 300)
    private String link;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "posicao", nullable = false, length = 10)
    private PosicaoBanner posicao = PosicaoBanner.HERO;

    @Column(name = "imagem_chave", length = 100)
    private String imagemChave;

    @Column(name = "ordem", nullable = false)
    private int ordem;

    @Column(name = "inicio_em")
    private LocalDate inicioEm;

    @Column(name = "fim_em")
    private LocalDate fimEm;

    @Builder.Default
    @Column(name = "situacao", nullable = false, length = 1)
    private Situacao situacao = Situacao.ATIVO;

    /** Vale no dia: ativo e dentro da janela de agendamento. */
    public boolean vigenteEm(LocalDate dia) {
        return situacao == Situacao.ATIVO
                && (inicioEm == null || !dia.isBefore(inicioEm))
                && (fimEm == null || !dia.isAfter(fimEm));
    }
}
