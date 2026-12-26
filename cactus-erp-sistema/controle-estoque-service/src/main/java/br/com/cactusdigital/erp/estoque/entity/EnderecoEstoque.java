package br.com.cactusdigital.erp.estoque.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "endereco_estoque")
public class EnderecoEstoque extends BaseEntity {

    @Column(name = "deposito_id", nullable = false)
    private Long depositoId;

    @Column(name = "rua", nullable = false, length = 10)
    private String rua;

    @Column(name = "predio", nullable = false, length = 10)
    private String predio;

    @Column(name = "nivel", nullable = false, length = 10)
    private String nivel;

    @Column(name = "posicao", nullable = false, length = 10)
    private String posicao;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo", nullable = false, length = 15)
    private TipoEndereco tipo;

    @Column(name = "capacidade", precision = 18, scale = 6)
    private BigDecimal capacidade;

    @Column(name = "ativo", nullable = false)
    private boolean ativo = true;

    public String getCodigo() {
        return String.join("-", rua, predio, nivel, posicao);
    }
}
