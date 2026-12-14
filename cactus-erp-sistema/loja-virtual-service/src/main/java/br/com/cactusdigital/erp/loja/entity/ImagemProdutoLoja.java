package br.com.cactusdigital.erp.loja.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Entity
@Table(name = "produto_loja_imagem")
public class ImagemProdutoLoja extends BaseEntity {

    @Column(name = "produto_loja_id", nullable = false)
    private Long produtoLojaId;

    @Column(name = "chave", nullable = false, length = 100)
    private String chave;

    @Column(name = "content_type", nullable = false, length = 30)
    private String contentType;

    @Column(name = "ordem", nullable = false)
    private int ordem;
}
