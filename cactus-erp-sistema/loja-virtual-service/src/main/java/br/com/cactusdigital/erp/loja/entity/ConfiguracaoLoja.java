package br.com.cactusdigital.erp.loja.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import br.com.cactusdigital.erp.common.domain.Situacao;
import jakarta.persistence.*;
import java.math.BigDecimal;
import lombok.*;
import lombok.experimental.SuperBuilder;

/** SEO, domínio, retirada na loja e e-mails de uma loja. Um registro por loja; sem linha vale o padrão. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Entity
@Table(name = "loja_configuracao")
public class ConfiguracaoLoja extends BaseEntity {

    @Column(name = "loja_id", nullable = false)
    private Long lojaId;

    @Column(name = "seo_titulo", length = 70)
    private String seoTitulo;

    @Column(name = "seo_descricao", length = 160)
    private String seoDescricao;

    @Column(name = "seo_palavras", length = 255)
    private String seoPalavras;

    @Builder.Default
    @Column(name = "indexavel", nullable = false)
    private boolean indexavel = true;

    @Column(name = "google_analytics_id", length = 30)
    private String googleAnalyticsId;

    @Column(name = "meta_pixel_id", length = 30)
    private String metaPixelId;

    @Column(name = "dominio_proprio", length = 120)
    private String dominioProprio;

    @Builder.Default
    @Column(name = "retirada_ativa", nullable = false)
    private boolean retiradaAtiva = true;

    @Column(name = "retirada_endereco", length = 300)
    private String retiradaEndereco;

    @Builder.Default
    @Column(name = "retirada_prazo_horas", nullable = false)
    private int retiradaPrazoHoras = 24;

    @Column(name = "retirada_instrucoes", length = 300)
    private String retiradaInstrucoes;

    @Column(name = "email_remetente_nome", length = 80)
    private String emailRemetenteNome;

    @Column(name = "email_responder_para", length = 120)
    private String emailResponderPara;

    @Column(name = "email_copia_lojista", length = 120)
    private String emailCopiaLojista;

    @Column(name = "email_assinatura", length = 500)
    private String emailAssinatura;

    @Builder.Default
    @Column(name = "email_aviso_novo_pedido", nullable = false)
    private boolean emailAvisoNovoPedido = true;

    @Builder.Default
    @Column(name = "email_confirmacao_cliente", nullable = false)
    private boolean emailConfirmacaoCliente = true;

    @Builder.Default
    @Column(name = "email_envio_cliente", nullable = false)
    private boolean emailEnvioCliente = true;

    @Builder.Default
    @Column(name = "email_carrinho_abandonado", nullable = false)
    private boolean emailCarrinhoAbandonado = true;

    @Builder.Default
    @Column(name = "avaliacao_exige_aprovacao", nullable = false)
    private boolean avaliacaoExigeAprovacao = false;

}
