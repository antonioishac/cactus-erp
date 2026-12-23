package br.com.cactuserp.pdv.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Parte de uma conta dividida entre clientes. Modos: {@link ModoDivisaoConta#I} (itens, cupom próprio) e
 * {@link ModoDivisaoConta#E}/{@link ModoDivisaoConta#V} (pagamento parcial; o cupom único sai no fechamento).
 */
@Entity
@Table(name = "CONTA_ABERTA_PARTE")
@Getter
@Setter
public class ContaAbertaParte {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ID_CONTA_ABERTA", nullable = false)
    private ContaAberta contaAberta;

    @Column(name = "NUMERO", nullable = false)
    private Integer numero;

    @Enumerated(EnumType.STRING)
    @Column(name = "MODO", length = 1, nullable = false, columnDefinition = "CHAR(1)")
    private ModoDivisaoConta modo;

    @Enumerated(EnumType.STRING)
    @Column(name = "STATUS", length = 1, nullable = false, columnDefinition = "CHAR(1)")
    private StatusParteConta status = StatusParteConta.P;

    @Column(name = "ROTULO", length = 60)
    private String rotulo;

    @Column(name = "VALOR_ITENS", precision = 18, scale = 6, nullable = false)
    private BigDecimal valorItens = BigDecimal.ZERO;

    @Column(name = "VALOR_SERVICO", precision = 18, scale = 6, nullable = false)
    private BigDecimal valorServico = BigDecimal.ZERO;

    @Column(name = "VALOR_TOTAL", precision = 18, scale = 6, nullable = false)
    private BigDecimal valorTotal = BigDecimal.ZERO;

    @Column(name = "ID_PDV_TIPO_PAGAMENTO")
    private Long idTipoPagamento;

    @Column(name = "VALOR_RECEBIDO", precision = 18, scale = 6)
    private BigDecimal valorRecebido;

    @Column(name = "VALOR_TROCO", precision = 18, scale = 6)
    private BigDecimal valorTroco;

    @Column(name = "ID_PDV_VENDA_CABECALHO")
    private Long idPdvVendaCabecalho;

    @Column(name = "ID_OPERADOR")
    private Long idOperador;

    @Column(name = "DATA_HORA", nullable = false)
    private LocalDateTime dataHora = LocalDateTime.now();

    public boolean ehPorItens() {
        return modo == ModoDivisaoConta.I;
    }
}
