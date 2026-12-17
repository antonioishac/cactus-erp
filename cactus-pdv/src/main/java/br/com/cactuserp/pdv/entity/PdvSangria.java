package br.com.cactuserp.pdv.entity;

import lombok.Getter;
import lombok.Setter;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Registro de sangria — saída de dinheiro do caixa.
 *
 * <p>Mapeia a tabela {@code PDV_SANGRIA}. Toda sangria está vinculada a um
 * {@link PdvMovimento} aberto e a um {@link PdvOperador} que a realizou.
 *
 * <p>Quando o valor excede o limite parametrizado da empresa, um
 * gerente/supervisor precisa autorizar — registrado em
 * {@link #gerenteAutorizador}.
 */
@Entity
@Table(name = "PDV_SANGRIA")
@Getter
@Setter
public class PdvSangria {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ID_PDV_MOVIMENTO", nullable = false)
    private PdvMovimento pdvMovimento;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ID_OPERADOR")
    private PdvOperador operador;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ID_GERENTE_AUTORIZADOR")
    private PdvOperador gerenteAutorizador;

    @Column(name = "DATA_SANGRIA")
    private LocalDate dataSangria;

    @Column(name = "HORA_SANGRIA", length = 8)
    private String horaSangria;

    @Column(name = "VALOR", precision = 18, scale = 6)
    private BigDecimal valor;

    @Column(name = "OBSERVACAO", length = 250)
    private String observacao;

    @Column(name = "ID_GERADO_DISPOSITIVO")
    private Integer idGeradoDispositivo;

    @Column(name = "ID_DISPOSITIVO", length = 100)
    private String idDispositivo;

    public PdvSangria() {}

    public void setPdvMovimento(PdvMovimento m) { this.pdvMovimento = m; }

    public void setOperador(PdvOperador op) { this.operador = op; }

    public void setGerenteAutorizador(PdvOperador g) { this.gerenteAutorizador = g; }

    public void setDataSangria(LocalDate d) { this.dataSangria = d; }

    public void setHoraSangria(String h) { this.horaSangria = h; }

    public void setValor(BigDecimal v) { this.valor = v; }

    public void setObservacao(String o) { this.observacao = o; }

    public void setIdGeradoDispositivo(Integer i) { this.idGeradoDispositivo = i; }

    public void setIdDispositivo(String d) { this.idDispositivo = d; }
}
