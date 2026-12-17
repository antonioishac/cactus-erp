package br.com.cactuserp.pdv.entity;

import lombok.Getter;
import lombok.Setter;
import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "PDV_CAIXA")
@Getter
@Setter
public class PdvCaixa {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID")
    private Long id;

    @Column(name = "NOME", length = 30)
    private String nome;

    @Column(name = "DATA_CADASTRO")
    private LocalDate dataCadastro;

    public PdvCaixa() {}

    public void setDataCadastro(LocalDate d) { this.dataCadastro = d; }

    @Override
    public String toString() {
        return nome != null ? nome : ("Caixa " + id);
    }
}
