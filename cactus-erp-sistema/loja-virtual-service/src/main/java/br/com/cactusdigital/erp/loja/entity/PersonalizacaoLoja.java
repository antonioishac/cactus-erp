package br.com.cactusdigital.erp.loja.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/** Marca e textos da vitrine além de cor primária/logo (que ficam em {@link Loja}). Um registro por loja. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Entity
@Table(name = "loja_personalizacao")
public class PersonalizacaoLoja extends BaseEntity {

    @Column(name = "loja_id", nullable = false)
    private Long lojaId;

    @Column(name = "cor_secundaria", length = 7)
    private String corSecundaria;

    @Column(name = "cor_destaque", length = 7)
    private String corDestaque;

    @Column(name = "slogan", length = 120)
    private String slogan;

    @Column(name = "texto_anuncio", length = 160)
    private String textoAnuncio;

    @Column(name = "sobre", length = 1000)
    private String sobre;

    @Column(name = "whatsapp", length = 20)
    private String whatsapp;

    @Column(name = "instagram", length = 100)
    private String instagram;

    @Column(name = "facebook", length = 100)
    private String facebook;

    @Column(name = "texto_rodape", length = 300)
    private String textoRodape;
}
