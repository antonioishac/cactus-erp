package br.com.cactuserp.pdv.entity;

import lombok.Getter;
import lombok.Setter;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Item lançado em uma conta aberta (mesa, comanda ou pedido).
 *
 * <p>Adota o mesmo padrão do {@link PdvVendaDetalhe}:
 * snapshot do produto (descrição/preço) preservado no lançamento,
 * cancelamento via flag (não remove fisicamente).
 */
@Entity
@Table(name = "CONTA_ABERTA_ITEM")
@Getter
@Setter
public class ContaAbertaItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ID_CONTA_ABERTA", nullable = false)
    private ContaAberta contaAberta;

    /** Parte (divisão por itens) a que o item foi alocado; nulo = ainda livre. Um item pertence a no máximo uma parte. */
    @Column(name = "ID_CONTA_ABERTA_PARTE")
    private Long idContaAbertaParte;

    public boolean estaAtivoELivre() {
        return situacao == SituacaoItemConta.A && idContaAbertaParte == null;
    }

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ID_PRODUTO", nullable = false)
    private Produto produto;

    @Column(name = "ITEM", nullable = false)
    private Integer item;

    @Column(name = "GTIN", length = 14)
    private String gtin;

    @Column(name = "DESCRICAO", length = 200, nullable = false)
    private String descricao;

    @Column(name = "QUANTIDADE", precision = 18, scale = 6, nullable = false)
    private BigDecimal quantidade;

    @Column(name = "VALOR_UNITARIO", precision = 18, scale = 6, nullable = false)
    private BigDecimal valorUnitario;

    @Column(name = "VALOR_DESCONTO", precision = 18, scale = 6, nullable = false)
    private BigDecimal valorDesconto = BigDecimal.ZERO;

    @Column(name = "VALOR_ACRESCIMO", precision = 18, scale = 6, nullable = false)
    private BigDecimal valorAcrescimo = BigDecimal.ZERO;

    @Column(name = "VALOR_TOTAL", precision = 18, scale = 6, nullable = false)
    private BigDecimal valorTotal;

    /** Acréscimo unitário dos adicionais, já incluído no valor unitário. */
    @Column(name = "VALOR_OPCOES", precision = 18, scale = 6, nullable = false)
    private BigDecimal valorOpcoes = BigDecimal.ZERO;

    /** Adicionais/opções escolhidos; nulo quando o item não tem. */
    @Column(name = "TEXTO_OPCOES", length = 255)
    private String textoOpcoes;

    /** S = fora da base da taxa de serviço (couvert). */
    @Enumerated(EnumType.STRING)
    @Column(name = "SEM_TAXA_SERVICO", length = 1, nullable = false, columnDefinition = "CHAR(1)")
    private SimNao semTaxaServico = SimNao.N;

    public boolean pagaTaxaServico() {
        return semTaxaServico != SimNao.S;
    }

    @Enumerated(EnumType.STRING)
    @Column(name = "SITUACAO", length = 1, nullable = false, columnDefinition = "CHAR(1)")
    private SituacaoItemConta situacao = SituacaoItemConta.A;

    @Column(name = "OBSERVACAO", length = 255)
    private String observacao;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ID_OPERADOR_LANCAMENTO", nullable = false)
    private PdvOperador operadorLancamento;

    @Column(name = "DATA_LANCAMENTO", nullable = false)
    private LocalDate dataLancamento;

    @Column(name = "HORA_LANCAMENTO", length = 8, nullable = false)
    private String horaLancamento;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ID_OPERADOR_CANCELAMENTO")
    private PdvOperador operadorCancelamento;

    @Column(name = "DATA_CANCELAMENTO")
    private LocalDate dataCancelamento;

    @Column(name = "HORA_CANCELAMENTO", length = 8)
    private String horaCancelamento;

    @Column(name = "MOTIVO_CANCELAMENTO", length = 255)
    private String motivoCancelamento;

    /** Quando o item saiu na comanda de produção; nulo = ainda não enviado. */
    @Column(name = "ENVIADO_PRODUCAO_EM")
    private java.time.LocalDateTime enviadoProducaoEm;

    /** Quando a produção foi avisada do cancelamento de um item já enviado. */
    @Column(name = "CANCELAMENTO_AVISADO_EM")
    private java.time.LocalDateTime cancelamentoAvisadoEm;

    public boolean aguardaProducao() {
        return situacao == SituacaoItemConta.A && enviadoProducaoEm == null;
    }

    public boolean aguardaAvisoCancelamento() {
        return situacao == SituacaoItemConta.C && enviadoProducaoEm != null && cancelamentoAvisadoEm == null;
    }

    public ContaAbertaItem() {}

    public boolean estaAtivo() { return situacao == SituacaoItemConta.A; }

    // ====== Getters / Setters ======

    public void setContaAberta(ContaAberta v) { this.contaAberta = v; }

    public void setQuantidade(BigDecimal v) { this.quantidade = v; }

    public void setValorUnitario(BigDecimal v) { this.valorUnitario = v; }

    public void setValorDesconto(BigDecimal v) { this.valorDesconto = v; }

    public void setValorAcrescimo(BigDecimal v) { this.valorAcrescimo = v; }

    public void setValorTotal(BigDecimal v) { this.valorTotal = v; }

    public void setSituacao(SituacaoItemConta s) { this.situacao = s; }

    public void setOperadorLancamento(PdvOperador v) { this.operadorLancamento = v; }

    public void setDataLancamento(LocalDate v) { this.dataLancamento = v; }

    public void setHoraLancamento(String v) { this.horaLancamento = v; }

    public void setOperadorCancelamento(PdvOperador v) { this.operadorCancelamento = v; }

    public void setDataCancelamento(LocalDate v) { this.dataCancelamento = v; }

    public void setHoraCancelamento(String v) { this.horaCancelamento = v; }

    public void setMotivoCancelamento(String v) { this.motivoCancelamento = v; }
}
