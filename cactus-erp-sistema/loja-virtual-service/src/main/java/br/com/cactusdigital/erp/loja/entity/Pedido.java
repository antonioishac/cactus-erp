package br.com.cactusdigital.erp.loja.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/**
 * Pedido — nasce do checkout de um {@link Carrinho} ({@code AGUARDANDO_PAGAMENTO}).
 * Diferente de {@code Carrinho}, fica atrás do RBAC de sempre (
 * {@code LOJA_CONSULTAR}/{@code LOJA_GERENCIAR}) — consulta/gestão é trabalho de
 * staff/lojista. {@code confirmarPagamento} é ação manual/webhook-ready nesta fatia
 * (sem gateway real integrado, ver CLAUDE.md "Controle financeiro").
 * <p>
 * Endereço de entrega achatado direto aqui (sem entidade própria) — simplificação
 * desta fatia, suficiente pro volume esperado de um pedido de e-commerce simples.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Entity
@Table(name = "pedido")
public class Pedido extends BaseEntity {

    @Column(name = "loja_id", nullable = false)
    private Long lojaId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cliente_loja_id", nullable = false)
    private ClienteLoja clienteLoja;

    @Column(name = "carrinho_id")
    private Long carrinhoId;

    @Column(name = "logradouro_entrega", length = 150)
    private String logradouroEntrega;

    @Column(name = "numero_entrega", length = 20)
    private String numeroEntrega;

    @Column(name = "complemento_entrega", length = 60)
    private String complementoEntrega;

    @Column(name = "bairro_entrega", length = 80)
    private String bairroEntrega;

    @Column(name = "cep_entrega", length = 8)
    private String cepEntrega;

    @Column(name = "municipio_entrega", length = 80)
    private String municipioEntrega;

    @Column(name = "uf_entrega", length = 2)
    private String ufEntrega;

    @Enumerated(EnumType.STRING)
    @Column(name = "forma_pagamento", nullable = false, length = 15)
    private FormaPagamentoLoja formaPagamento;

    /** Só com {@code DINHEIRO}: valor com que o comprador vai pagar, para levar o troco. */
    @Column(name = "troco_para", precision = 18, scale = 6)
    private BigDecimal trocoPara;

    @Builder.Default
    @Column(name = "valor_subtotal", nullable = false, precision = 18, scale = 6)
    private BigDecimal valorSubtotal = BigDecimal.ZERO;

    @Column(name = "valor_frete", precision = 18, scale = 6)
    private BigDecimal valorFrete;

    @Column(name = "valor_desconto", precision = 18, scale = 6)
    private BigDecimal valorDesconto;

    /** Crédito de fidelidade usado; já somado em {@code valorDesconto}. */
    @Column(name = "saldo_usado", precision = 18, scale = 6)
    private BigDecimal saldoUsado;

    @Column(name = "cupom_codigo", length = 30)
    private String cupomCodigo;

    @Column(name = "servico_frete", length = 30)
    private String servicoFrete;

    @Column(name = "prazo_frete_dias")
    private Integer prazoFreteDias;

    @Builder.Default
    @Column(name = "valor_total", nullable = false, precision = 18, scale = 6)
    private BigDecimal valorTotal = BigDecimal.ZERO;

    /** Juros do parcelamento no cartão, já embutidos em {@code valorTotal}; zero para PIX, boleto ou até as parcelas sem juros. */
    @Builder.Default
    @Column(name = "valor_juros", nullable = false, precision = 18, scale = 6)
    private BigDecimal valorJuros = BigDecimal.ZERO;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "situacao", nullable = false, length = 20)
    private SituacaoPedido situacao = SituacaoPedido.AGUARDANDO_PAGAMENTO;

    /** Detalhe de delivery; nulo quando a loja não usa. */
    @Enumerated(EnumType.STRING)
    @Column(name = "etapa", length = 20)
    private EtapaDelivery etapa;

    /** Minutos estimados para entrega ou retirada, gravados no checkout. */
    @Column(name = "tempo_estimado_min")
    private Integer tempoEstimadoMin;

    @Column(name = "data_pagamento")
    private Instant dataPagamento;

    @Column(name = "data_entrega")
    private Instant dataEntrega;

    @Column(name = "transportadora", length = 60)
    private String transportadora;

    @Column(name = "codigo_rastreio", length = 40)
    private String codigoRastreio;

    @Column(name = "motivo_cancelamento", length = 250)
    private String motivoCancelamento;

    @Column(name = "entregador_id")
    private Long entregadorId;

    /** Código que o comprador informa ao entregador para confirmar o recebimento. */
    @Column(name = "codigo_entrega", length = 4)
    private String codigoEntrega;

    @Builder.Default
    @Column(name = "tentativas_codigo", nullable = false)
    private int tentativasCodigo = 0;

    /** Quando a loja acertou a taxa e o dinheiro deste pedido com o entregador. */
    @Column(name = "acerto_em")
    private Instant acertoEm;

    @Builder.Default
    @OneToMany(mappedBy = "pedido", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    private List<ItemPedido> itens = new ArrayList<>();

    /** Total sem os juros do parcelamento: a base de cálculo das opções de parcelamento. */
    public BigDecimal getValorTotalSemJuros() {
        return valorTotal.subtract(valorJuros == null ? BigDecimal.ZERO : valorJuros);
    }

    /** Troca os juros embutidos no total (idempotente: recalcula a partir do total sem juros). */
    public void aplicarJuros(BigDecimal novosJuros) {
        BigDecimal base = getValorTotalSemJuros();
        this.valorJuros = novosJuros;
        this.valorTotal = base.add(novosJuros);
    }
}
