package br.com.cactuserp.pdv.entity;

import lombok.Getter;
import lombok.Setter;
import jakarta.persistence.*;

/**
 * Cadastro de uma mesa física da loja.
 *
 * <p>READ-ONLY no PDV — quem cadastra/edita é o sistema back-office,
 * que replica via mensageria.
 *
 * <p>A mesa NÃO carrega o status "ocupada/livre" diretamente — isso
 * vem da existência de uma {@link ContaAberta} em status A vinculada
 * a ela. Mesa só guarda o cadastro físico (número, setor, capacidade).
 */
@Entity
@Table(name = "MESA")
@Getter
@Setter
public class Mesa {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID")
    private Long id;

    @Column(name = "NUMERO", nullable = false)
    private Integer numero;

    @Column(name = "SETOR", length = 50)
    private String setor;

    @Column(name = "CAPACIDADE")
    private Integer capacidade;

    /** A=Ativa (aparece no PDV), I=Inativa */
    @Column(name = "SITUACAO", length = 1, nullable = false)
    private String situacao;

    public Mesa() {}

    public boolean isAtiva() { return "A".equals(situacao); }

    // ====== Getters / Setters ======
}
