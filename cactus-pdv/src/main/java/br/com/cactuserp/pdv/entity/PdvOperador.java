package br.com.cactuserp.pdv.entity;

import lombok.Getter;
import lombok.Setter;
import jakarta.persistence.*;

@Entity
@Table(name = "PDV_OPERADOR")
@Getter
@Setter
public class PdvOperador {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID")
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "ID_COLABORADOR", nullable = false)
    private Colaborador colaborador;

    @Column(name = "LOGIN", length = 20)
    private String login;

    @Column(name = "SENHA", length = 100)
    private String senha;

    public PdvOperador() {}

    public void setColaborador(Colaborador c) { this.colaborador = c; }
}
