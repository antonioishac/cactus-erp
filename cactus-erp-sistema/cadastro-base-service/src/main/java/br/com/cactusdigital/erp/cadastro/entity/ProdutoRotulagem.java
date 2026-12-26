package br.com.cactusdigital.erp.cadastro.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Dados de rótulo de alimento; nutrientes por 100 g/ml. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "produto_rotulagem")
public class ProdutoRotulagem extends BaseEntity {

    @Column(name = "produto_id", nullable = false, unique = true)
    private Long produtoId;

    private String unidadeBase;
    private BigDecimal porcao;
    private String medidaCaseira;
    private String porcoesEmbalagem;
    private BigDecimal valorEnergetico;
    private BigDecimal carboidratos;
    private BigDecimal acucaresTotais;
    private BigDecimal acucaresAdicionados;
    private BigDecimal proteinas;
    private BigDecimal gordurasTotais;
    private BigDecimal gordurasSaturadas;
    private BigDecimal gordurasTrans;
    private BigDecimal fibra;
    private BigDecimal sodio;
    private String ingredientes;
    private String alergenicos;
    private String podeConter;
    private Boolean contemGluten;
    private Boolean contemLactose;
    private String conservacao;
    private boolean altoAcucar;
    private boolean altoGorduraSaturada;
    private boolean altoSodio;
}
