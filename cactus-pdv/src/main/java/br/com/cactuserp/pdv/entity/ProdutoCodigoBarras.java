package br.com.cactuserp.pdv.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/** Código de embalagem do produto (vem do ERP): a leitura vende {@code fator} unidades. */
@Entity
@Table(name = "PRODUTO_CODIGO_BARRAS")
@Getter
@Setter
public class ProdutoCodigoBarras {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID")
    private Long id;

    @Column(name = "ID_PRODUTO")
    private Long produtoId;

    @Column(name = "CODIGO", length = 14)
    private String codigo;

    @Column(name = "FATOR")
    private BigDecimal fator;
}
