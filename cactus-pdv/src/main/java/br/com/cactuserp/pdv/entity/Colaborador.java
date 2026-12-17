package br.com.cactuserp.pdv.entity;

import lombok.Getter;
import lombok.Setter;
import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "COLABORADOR")
@Getter
@Setter
public class Colaborador {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID")
    private Long id;

    @Column(name = "NOME", length = 100)
    private String nome;

    @Column(name = "CPF", length = 11)
    private String cpf;

    @Column(name = "TELEFONE", length = 15)
    private String telefone;

    @Column(name = "CELULAR", length = 15)
    private String celular;

    @Column(name = "EMAIL", length = 250)
    private String email;

    @Column(name = "COMISSAO_VISTA", precision = 18, scale = 6)
    private BigDecimal comissaoVista;

    @Column(name = "COMISSAO_PRAZO", precision = 18, scale = 6)
    private BigDecimal comissaoPrazo;

    @Enumerated(EnumType.STRING)
    @Column(name = "NIVEL_AUTORIZACAO", length = 1, columnDefinition = "CHAR(1)")
    private NivelAutorizacao nivelAutorizacao;

    @Enumerated(EnumType.STRING)
    @Column(name = "ENTREGADOR_VEICULO", length = 1, columnDefinition = "CHAR(1)")
    private EntregadorVeiculo entregadorVeiculo;

    public Colaborador() {}

    public void setComissaoVista(BigDecimal v) { this.comissaoVista = v; }
    public void setComissaoPrazo(BigDecimal v) { this.comissaoPrazo = v; }
    public void setNivelAutorizacao(NivelAutorizacao n) { this.nivelAutorizacao = n; }
    public void setEntregadorVeiculo(EntregadorVeiculo v) { this.entregadorVeiculo = v; }
}
