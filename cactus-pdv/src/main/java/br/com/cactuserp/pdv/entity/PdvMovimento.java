package br.com.cactuserp.pdv.entity;

import lombok.Getter;
import lombok.Setter;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "PDV_MOVIMENTO")
@Getter
@Setter
public class PdvMovimento {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID")
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "ID_PDV_OPERADOR")
    private PdvOperador operador;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "ID_PDV_CAIXA")
    private PdvCaixa caixa;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "ID_GERENTE_SUPERVISOR")
    private PdvOperador gerenteSupervisor;

    @Column(name = "DATA_ABERTURA")
    private LocalDate dataAbertura;

    @Column(name = "HORA_ABERTURA", length = 8)
    private String horaAbertura;

    @Column(name = "DATA_FECHAMENTO")
    private LocalDate dataFechamento;

    @Column(name = "HORA_FECHAMENTO", length = 8)
    private String horaFechamento;

    @Column(name = "VALOR_FUNDO_INICIAL", precision = 18, scale = 6)
    private BigDecimal valorFundoInicial;

    @Column(name = "TOTAL_SUPRIMENTO", precision = 18, scale = 6)
    private BigDecimal totalSuprimento;

    @Column(name = "TOTAL_SANGRIA", precision = 18, scale = 6)
    private BigDecimal totalSangria;

    @Column(name = "TOTAL_NAO_FISCAL", precision = 18, scale = 6)
    private BigDecimal totalNaoFiscal;

    @Column(name = "TOTAL_VENDA", precision = 18, scale = 6)
    private BigDecimal totalVenda;

    @Column(name = "TOTAL_DESCONTO", precision = 18, scale = 6)
    private BigDecimal totalDesconto;

    @Column(name = "TOTAL_ACRESCIMO", precision = 18, scale = 6)
    private BigDecimal totalAcrescimo;

    @Column(name = "TOTAL_FINAL", precision = 18, scale = 6)
    private BigDecimal totalFinal;

    @Column(name = "TOTAL_RECEBIDO", precision = 18, scale = 6)
    private BigDecimal totalRecebido;

    @Column(name = "TOTAL_TROCO", precision = 18, scale = 6)
    private BigDecimal totalTroco;

    @Column(name = "TOTAL_CANCELADO", precision = 18, scale = 6)
    private BigDecimal totalCancelado;

    @Enumerated(EnumType.STRING)
    @Column(name = "STATUS_MOVIMENTO", length = 1, nullable = false, columnDefinition = "CHAR(1)")
    private StatusMovimento statusMovimento;

    @Column(name = "ID_GERADO_DISPOSITIVO")
    private Integer idGeradoDispositivo;

    @Column(name = "ID_DISPOSITIVO", length = 100)
    private String idDispositivo;

    @Column(name = "VALOR_FISICO_CONFERIDO", precision = 18, scale = 6)
    private BigDecimal valorFisicoConferido;

    @Column(name = "VALOR_DIVERGENCIA", precision = 18, scale = 6)
    private BigDecimal valorDivergencia;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ID_GERENTE_FECHAMENTO")
    private PdvOperador gerenteFechamento;

    public PdvMovimento() {}

    public void setOperador(PdvOperador o) { this.operador = o; }
    public void setCaixa(PdvCaixa c) { this.caixa = c; }
    public void setGerenteSupervisor(PdvOperador g) { this.gerenteSupervisor = g; }
    public void setDataAbertura(LocalDate d) { this.dataAbertura = d; }
    public void setHoraAbertura(String h) { this.horaAbertura = h; }

    public void setDataFechamento(LocalDate d) { this.dataFechamento = d; }
    public void setHoraFechamento(String h) { this.horaFechamento = h; }
    public void setTotalSuprimento(BigDecimal v) { this.totalSuprimento = v; }
    public void setTotalSangria(BigDecimal v) { this.totalSangria = v; }
    public void setTotalNaoFiscal(BigDecimal v) { this.totalNaoFiscal = v; }
    public void setTotalVenda(BigDecimal v) { this.totalVenda = v; }
    public void setTotalDesconto(BigDecimal v) { this.totalDesconto = v; }
    public void setTotalAcrescimo(BigDecimal v) { this.totalAcrescimo = v; }
    public void setTotalFinal(BigDecimal v) { this.totalFinal = v; }
    public void setTotalRecebido(BigDecimal v) { this.totalRecebido = v; }
    public void setTotalTroco(BigDecimal v) { this.totalTroco = v; }
    public void setTotalCancelado(BigDecimal v) { this.totalCancelado = v; }
    public void setStatusMovimento(StatusMovimento s) { this.statusMovimento = s; }
    public void setIdGeradoDispositivo(Integer i) { this.idGeradoDispositivo = i; }
    public void setIdDispositivo(String s) { this.idDispositivo = s; }
}
