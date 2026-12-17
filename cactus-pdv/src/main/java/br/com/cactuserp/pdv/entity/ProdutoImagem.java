package br.com.cactuserp.pdv.entity;

import lombok.Getter;
import lombok.Setter;
import jakarta.persistence.*;

import java.util.Objects;

@Entity
@Table(name = "PRODUTO_IMAGEM")
@Getter
@Setter
public class ProdutoImagem {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ID_PRODUTO", nullable = false)
    private Produto produto;

    @Column(name = "CAMINHO")
    private String caminho;

    @Column(name = "NOME_ARQUIVO")
    private String nomeArquivo;

    @Column(name = "MIME_TYPE")
    private String mimeType;

    @Column(name = "PRINCIPAL")
    private String principal;  // "S" ou "N"

    @Column(name = "SITUACAO")
    private String situacao;   // "A" ou "I"

    @Column(name = "ORDEM_EXIBICAO")
    private Integer ordemExibicao;

    @Override
    public boolean equals(Object o) {
        if (o == null || getClass() != o.getClass()) return false;
        ProdutoImagem that = (ProdutoImagem) o;
        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
