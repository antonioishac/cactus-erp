package br.com.cactusdigital.erp.loja.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/** Tentativa de pagamento de um {@link Pedido} num gateway; única por (gateway, referência externa). */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Entity
@Table(name = "pagamento_pedido")
public class PagamentoPedido extends BaseEntity {

    @Column(name = "pedido_id", nullable = false)
    private Long pedidoId;

    @Column(name = "gateway", nullable = false, length = 30)
    private String gateway;

    @Column(name = "referencia_externa", nullable = false, length = 80)
    private String referenciaExterna;

    @Enumerated(EnumType.STRING)
    @Column(name = "forma_pagamento", nullable = false, length = 20)
    private FormaPagamentoLoja formaPagamento;

    /** Valor cobrado do comprador (já com os juros do parcelamento, se houver). */
    @Column(name = "valor", nullable = false, precision = 18, scale = 2)
    private BigDecimal valor;

    @Enumerated(EnumType.STRING)
    @Column(name = "situacao", nullable = false, length = 15)
    @lombok.Builder.Default
    private SituacaoPagamento situacao = SituacaoPagamento.PENDENTE;

    @Column(name = "codigo_pagamento", length = 500)
    private String codigoPagamento;

    @Column(name = "expira_em")
    private Instant expiraEm;

    @Column(name = "chave_idempotencia", length = 80)
    private String chaveIdempotencia;

    @Column(name = "parcelas", nullable = false)
    @lombok.Builder.Default
    private int parcelas = 1;

    @Column(name = "valor_juros", nullable = false, precision = 18, scale = 2)
    @lombok.Builder.Default
    private BigDecimal valorJuros = BigDecimal.ZERO;

    @Column(name = "valor_reembolsado", nullable = false, precision = 18, scale = 2)
    @lombok.Builder.Default
    private BigDecimal valorReembolsado = BigDecimal.ZERO;

    @Column(name = "cartao_bandeira", length = 20)
    private String cartaoBandeira;

    @Column(name = "cartao_final", length = 4)
    private String cartaoFinal;

    @Column(name = "score_antifraude")
    private Integer scoreAntifraude;

    @Column(name = "motivos_antifraude", length = 300)
    private String motivosAntifraude;

    @Column(name = "motivo_recusa", length = 200)
    private String motivoRecusa;

    @Column(name = "data_aprovacao")
    private Instant dataAprovacao;

    /** Muda a situação respeitando a máquina de estados; transição fora dela é erro de fluxo. */
    public void transitar(SituacaoPagamento destino) {
        if (!situacao.podeIrPara(destino)) {
            throw new IllegalStateException("Pagamento " + getId() + ": transição inválida " + situacao + " → " + destino);
        }
        situacao = destino;
        if (destino == SituacaoPagamento.APROVADO) {
            dataAprovacao = Instant.now();
        }
    }

    public BigDecimal saldoReembolsavel() {
        return valor.subtract(valorReembolsado);
    }
}
