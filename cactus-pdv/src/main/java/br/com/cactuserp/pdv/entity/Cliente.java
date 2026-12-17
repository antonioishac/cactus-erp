package br.com.cactuserp.pdv.entity;

import lombok.Getter;
import lombok.Setter;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

@Entity
@Table(name = "cliente")
@Getter
@Setter
public class Cliente {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID", nullable = false, columnDefinition = "INT UNSIGNED")
    private Long id;

    @Column(name = "NOME", length = 150)
    private String nome;

    @Column(name = "FANTASIA", length = 150)
    private String fantasia;

    @Column(name = "EMAIL", length = 250)
    private String email;

    @Column(name = "URL", length = 250)
    private String url;

    @Column(name = "CPF_CNPJ", length = 14)
    private String cpfCnpj;

    @Column(name = "RG", length = 20)
    private String rg;

    @Column(name = "ORGAO_RG", length = 20)
    private String orgaoRg;

    @Column(name = "DATA_EMISSAO_RG")
    private LocalDate dataEmissaoRg;

    @Enumerated(EnumType.STRING)
    @Column(name = "SEXO", length = 1, columnDefinition = "CHAR(1)")
    private Sexo sexo;

    @Column(name = "INSCRICAO_ESTADUAL", length = 30)
    private String inscricaoEstadual;

    @Column(name = "INSCRICAO_MUNICIPAL", length = 30)
    private String inscricaoMunicipal;

    @Enumerated(EnumType.STRING)
    @Column(name = "TIPO_PESSOA", length = 1, columnDefinition = "CHAR(1)")
    private TipoPessoa tipoPessoa;

    @Column(name = "DATA_CADASTRO")
    private LocalDate dataCadastro;

    @Column(name = "LOGRADOURO", length = 250)
    private String logradouro;

    @Column(name = "NUMERO", length = 10)
    private String numero;

    @Column(name = "COMPLEMENTO", length = 100)
    private String complemento;

    @Column(name = "CEP", length = 8)
    private String cep;

    @Column(name = "BAIRRO", length = 100)
    private String bairro;

    @Column(name = "CIDADE", length = 100)
    private String cidade;

    @Column(name = "UF", length = 2, columnDefinition = "CHAR(2)")
    private String uf;

    @Column(name = "TELEFONE", length = 15)
    private String telefone;

    @Column(name = "CELULAR", length = 15)
    private String celular;

    @Column(name = "CONTATO", length = 50)
    private String contato;

    @Column(name = "CODIGO_IBGE_CIDADE", columnDefinition = "INT UNSIGNED")
    private Long codigoIbgeCidade;

    @Column(name = "CODIGO_IBGE_UF", columnDefinition = "INT UNSIGNED")
    private Long codigoIbgeUf;

    @Enumerated(EnumType.STRING)
    @Column(name = "FIDELIDADE_AVISO", length = 1, columnDefinition = "CHAR(1)")
    private FidelidadeAviso fidelidadeAviso;

    @Column(name = "FIDELIDADE_QUANTIDADE")
    private Integer fidelidadeQuantidade;

    @Column(name = "FIDELIDADE_VALOR", precision = 18, scale = 6)
    private BigDecimal fidelidadeValor;

    @Column(name = "FIADO_VALOR_TETO", precision = 18, scale = 6)
    private BigDecimal fiadoValorTeto;

    // ===== Construtores =====

    public Cliente() {
    }

    // ===== Getters e Setters =====

    // ===== equals, hashCode e toString =====

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Cliente)) return false;
        Cliente cliente = (Cliente) o;
        return id != null && Objects.equals(id, cliente.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "Cliente{" +
                "id=" + id +
                ", nome='" + nome + '\'' +
                ", cpfCnpj='" + cpfCnpj + '\'' +
                ", tipoPessoa=" + tipoPessoa +
                '}';
    }
}
