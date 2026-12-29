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

/**
 * Loja — o TENANT da plataforma white-label multi-nicho (ver CLAUDE.md, ANÁLISE: LOJA
 * VIRTUAL B2C). Diferente de {@code Empresa} (cadastro-base-service, que cobre
 * matriz/filial de UM cliente-ERP), {@code Loja} isola lojistas DIFERENTES e
 * mutuamente estranhos dentro de uma implantação compartilhada — toda tabela de
 * catálogo/pedido deste serviço carrega {@code loja_id}, mesmo padrão de
 * discriminador que {@code empresa_id} já cumpre hoje pra multi-filial.
 * <p>
 * {@code subdominio} é a chave de roteamento white-label (ex: "boutique-maria" →
 * boutique-maria.cactusloja.com.br) — resolução de tenant por subdomínio/domínio
 * próprio fica pra quando o BFF de storefront for construído (fora de escopo desta
 * fatia, que só cobre administração de catálogo).
 * <p>
 * <b>Modelo de monetização (decisão do usuário, 2026-09-04)</b>: SaaS por assinatura
 * fixa — {@code planoAssinatura}/{@code situacaoAssinatura} são metadado simples,
 * SEM motor de cobrança recorrente nem split de pagamento (a Cactus não participa do
 * valor de cada venda; o pagamento do cliente final vai 100% pro lojista via as
 * credenciais de gateway PRÓPRIAS dele — configuração de gateway fica pra quando o
 * checkout for construído, fora de escopo desta fatia).
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Entity
@Table(name = "loja")
public class Loja extends BaseEntity {

    @Column(name = "nome", nullable = false, length = 120)
    private String nome;

    @Column(name = "razao_social", length = 150)
    private String razaoSocial;

    @Column(name = "cnpj", length = 14)
    private String cnpj;

    /**
     * Referência SOLTA pro {@code Empresa} do cadastro-base-service — resolve qual
     * {@code EmpresaConfiguracaoFiscal} (certificado/série/ambiente) usar pra emitir
     * NFC-e dos pedidos desta loja (Fase 13, sub-fase 3). Nullable — nem toda loja tem
     * emissão fiscal configurada ainda (o modo standalone puro, catálogo+carrinho, não
     * exige isso pra funcionar).
     */
    @Column(name = "empresa_id")
    private Long empresaId;

    /** Chave de roteamento white-label — ver Javadoc da classe. */
    @Column(name = "subdominio", nullable = false, unique = true, length = 60)
    private String subdominio;

    @Column(name = "email_contato", length = 120)
    private String emailContato;

    @Column(name = "telefone", length = 20)
    private String telefone;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "plano_assinatura", nullable = false, length = 15)
    private PlanoAssinatura planoAssinatura = PlanoAssinatura.BASICO;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "situacao_assinatura", nullable = false, length = 15)
    private SituacaoAssinatura situacaoAssinatura = SituacaoAssinatura.ATIVA;

    @Column(name = "data_inicio_assinatura")
    private LocalDate dataInicioAssinatura;

    @Column(name = "frete_gratis_acima", precision = 18, scale = 2)
    private java.math.BigDecimal freteGratisAcima;

    /** Padrões de embalagem (frete) para item sem peso/dimensões no produto e na variante. */
    @Column(name = "peso_padrao_kg", precision = 10, scale = 3)
    private java.math.BigDecimal pesoPadraoKg;

    @Column(name = "comprimento_padrao_cm", precision = 7, scale = 1)
    private java.math.BigDecimal comprimentoPadraoCm;

    @Column(name = "largura_padrao_cm", precision = 7, scale = 1)
    private java.math.BigDecimal larguraPadraoCm;

    @Column(name = "altura_padrao_cm", precision = 7, scale = 1)
    private java.math.BigDecimal alturaPadraoCm;

    /** Modo canal: depósito do ERP de onde saem as vendas online; nulo = loja independente. Definido pela plataforma. */
    @Column(name = "deposito_erp_id")
    private Long depositoErpId;

    /** Modo canal: cliente do ERP que recebe os títulos das vendas online; nulo = não gera título. */
    @Column(name = "cliente_erp_id")
    private Long clienteErpId;

    @Column(name = "cor_primaria", length = 7)
    private String corPrimaria;

    @Column(name = "logo_chave", length = 100)
    private String logoChave;

    @Builder.Default
    @Column(name = "situacao", nullable = false, length = 1)
    private Situacao situacao = Situacao.ATIVO;

    @jakarta.persistence.Column(name = "venda_vendedor_erp_id")
    private Long vendaVendedorErpId;

    @jakarta.persistence.Column(name = "venda_condicao_erp_id")
    private Long vendaCondicaoErpId;

    @jakarta.persistence.Column(name = "venda_nota_tipo_erp_id")
    private Long vendaNotaTipoErpId;

    @jakarta.persistence.Column(name = "venda_forma_erp_id")
    private Long vendaFormaErpId;

    public br.com.cactusdigital.erp.loja.dto.VinculoVendaRequest vinculoVenda() {
        return new br.com.cactusdigital.erp.loja.dto.VinculoVendaRequest(
                vendaVendedorErpId, vendaCondicaoErpId, vendaNotaTipoErpId, vendaFormaErpId);
    }
}
