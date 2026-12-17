package br.com.cactuserp.pdv.entity;

import lombok.Getter;
import lombok.Setter;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Movimentação de estoque — livro-razão de todas as alterações em
 * {@link Produto#getQuantidadeEstoque()}.
 *
 * <p>Mapeia a tabela {@code ESTOQUE_MOVIMENTO}. Todo ponto do sistema que
 * precise alterar o saldo de estoque de um produto deve fazer isso através
 * de {@code EstoqueMovimentoService#registrarMovimento(...)}, que grava um
 * registro aqui e só então atualiza {@code PRODUTO.QUANTIDADE_ESTOQUE} —
 * nunca alterar o saldo diretamente por fora desse fluxo, sob pena de
 * perder o histórico auditável.
 *
 * <p>{@link #quantidade} é sempre um valor positivo; o efeito sobre o saldo
 * (soma ou subtração) é determinado pelo {@link #tipoMovimento}.
 *
 * @see TipoMovimentoEstoque
 */
@Entity
@Table(name = "ESTOQUE_MOVIMENTO")
@Getter
@Setter
public class EstoqueMovimento {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ID_PRODUTO", nullable = false)
    private Produto produto;

    @Enumerated(EnumType.STRING)
    @Column(name = "TIPO_MOVIMENTO", length = 1, nullable = false, columnDefinition = "CHAR(1)")
    private TipoMovimentoEstoque tipoMovimento;

    @Column(name = "QUANTIDADE", precision = 18, scale = 6, nullable = false)
    private BigDecimal quantidade;

    @Column(name = "QUANTIDADE_ANTERIOR", precision = 18, scale = 6, nullable = false)
    private BigDecimal quantidadeAnterior;

    @Column(name = "QUANTIDADE_NOVA", precision = 18, scale = 6, nullable = false)
    private BigDecimal quantidadeNova;

    /** Preenchido quando o movimento vem de uma venda (TIPO_MOVIMENTO = S). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ID_PDV_VENDA_DETALHE")
    private PdvVendaDetalhe vendaDetalhe;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ID_OPERADOR")
    private PdvOperador operador;

    @Column(name = "DATA_MOVIMENTO", nullable = false)
    private LocalDate dataMovimento;

    @Column(name = "HORA_MOVIMENTO", length = 8, nullable = false)
    private String horaMovimento;

    @Column(name = "OBSERVACAO", length = 250)
    private String observacao;

    @Column(name = "ID_DISPOSITIVO", length = 100)
    private String idDispositivo;

    public EstoqueMovimento() {}
}
