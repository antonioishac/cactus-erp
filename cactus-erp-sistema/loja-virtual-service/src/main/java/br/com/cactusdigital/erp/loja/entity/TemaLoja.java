package br.com.cactusdigital.erp.loja.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/** Tema, SEO, domínio e imagens de marca da vitrine. Um registro por loja; sem registro vale o padrão. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Entity
@Table(name = "loja_tema")
public class TemaLoja extends BaseEntity {

    @Column(name = "loja_id", nullable = false)
    private Long lojaId;

    @Column(name = "cor_fundo", length = 7)
    private String corFundo;

    @Column(name = "cor_texto", length = 7)
    private String corTexto;

    @Column(name = "cor_fundo_escuro", length = 7)
    private String corFundoEscuro;

    @Column(name = "cor_texto_escuro", length = 7)
    private String corTextoEscuro;

    @Builder.Default
    @Column(name = "fonte", nullable = false, length = 40)
    private String fonte = "Inter";

    @Builder.Default
    @Column(name = "raio_borda", nullable = false)
    private int raioBorda = 8;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "estilo_botao", nullable = false, length = 12)
    private EstiloBotao estiloBotao = EstiloBotao.ARREDONDADO;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "estilo_card", nullable = false, length = 10)
    private EstiloCard estiloCard = EstiloCard.SOMBRA;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "densidade", nullable = false, length = 12)
    private Densidade densidade = Densidade.CONFORTAVEL;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "modo_tema", nullable = false, length = 10)
    private ModoTema modoTema = ModoTema.CLARO;

    @Builder.Default
    @Column(name = "colunas_grade", nullable = false)
    private int colunasGrade = 4;

    /** "SECAO:1,SECAO:0" na ordem de exibição; nulo = padrão. */
    @Column(name = "home_secoes", length = 200)
    private String homeSecoes;

    @Column(name = "css_customizado", columnDefinition = "TEXT")
    private String cssCustomizado;

    @Column(name = "logo_escuro_chave", length = 100)
    private String logoEscuroChave;

    @Column(name = "favicon_chave", length = 100)
    private String faviconChave;

    @Column(name = "imagem_social_chave", length = 100)
    private String imagemSocialChave;

    @Builder.Default
    @Column(name = "moeda", nullable = false, length = 3, columnDefinition = "CHAR(3)")
    private String moeda = "BRL";

    @Builder.Default
    @Column(name = "idioma", nullable = false, length = 5)
    private String idioma = "pt-BR";

    @Column(name = "texto_parcelamento", length = 160)
    private String textoParcelamento;

    @Column(name = "aviso_link", length = 300)
    private String avisoLink;

    public String chaveDe(TipoMarca tipo) {
        return switch (tipo) {
            case LOGO_ESCURO -> logoEscuroChave;
            case FAVICON -> faviconChave;
            case IMAGEM_SOCIAL -> imagemSocialChave;
        };
    }

    public void definirChave(TipoMarca tipo, String chave) {
        switch (tipo) {
            case LOGO_ESCURO -> logoEscuroChave = chave;
            case FAVICON -> faviconChave = chave;
            case IMAGEM_SOCIAL -> imagemSocialChave = chave;
        }
    }
}
