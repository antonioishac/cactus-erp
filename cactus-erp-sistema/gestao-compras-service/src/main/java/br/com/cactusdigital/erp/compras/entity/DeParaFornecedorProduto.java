package br.com.cactusdigital.erp.compras.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import lombok.*;
import lombok.experimental.SuperBuilder;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Entity
@Table(name = "de_para_fornecedor_produto")
public class DeParaFornecedorProduto extends BaseEntity {

    private Long fornecedorId;
    private String codigoFornecedor;
    private String unidadeFornecedor;
    private String gtin;
    private Long produtoId;
    private BigDecimal fatorConversao;
}
