package br.com.cactusdigital.erp.producao.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import br.com.cactusdigital.erp.common.domain.FiltroEmpresa;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.Filter;

/** Material enviado para industrialização em terceiro. É só controle: o saldo continua sendo da empresa. */
@Getter
@Setter
@NoArgsConstructor
@Filter(name = FiltroEmpresa.NOME)
@Entity
@Table(name = "remessa_terceiro")
public class RemessaTerceiro extends BaseEntity {

    @Column(name = "empresa_id", nullable = false, updatable = false)
    private Long empresaId;

    @Column(name = "terceiro", nullable = false, length = 150)
    private String terceiro;

    @Column(name = "produto_id", nullable = false)
    private Long produtoId;

    @Column(name = "produto_nome", nullable = false, length = 200)
    private String produtoNome;

    @Column(name = "unidade", length = 10)
    private String unidade;

    @Column(name = "quantidade", nullable = false, precision = 18, scale = 6)
    private BigDecimal quantidade;

    @Column(name = "quantidade_retornada", nullable = false, precision = 18, scale = 6)
    private BigDecimal quantidadeRetornada = BigDecimal.ZERO;

    @Column(name = "data_remessa", nullable = false)
    private LocalDate dataRemessa;

    @Column(name = "prazo_retorno")
    private LocalDate prazoRetorno;

    @Column(name = "documento", length = 60)
    private String documento;

    @Column(name = "pendente", nullable = false)
    private boolean pendente = true;

    @Version
    @Column(name = "versao", nullable = false)
    private Long versao;

    @ElementCollection
    @BatchSize(size = 100)
    @CollectionTable(name = "remessa_terceiro_retorno", joinColumns = @JoinColumn(name = "remessa_id"))
    private List<RetornoTerceiro> retornos = new ArrayList<>();

    public BigDecimal saldo() {
        return quantidade.subtract(quantidadeRetornada);
    }

    public void retornar(RetornoTerceiro retorno) {
        retornos.add(retorno);
        quantidadeRetornada = quantidadeRetornada.add(retorno.getQuantidade());
        pendente = saldo().signum() > 0;
    }
}
