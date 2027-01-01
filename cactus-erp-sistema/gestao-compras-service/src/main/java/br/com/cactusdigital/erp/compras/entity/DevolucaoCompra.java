package br.com.cactusdigital.erp.compras.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import br.com.cactusdigital.erp.common.domain.FiltroEmpresa;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.*;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.Filter;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Devolução a fornecedor sem NF-e: baixa o estoque e abate o contas a pagar. Imutável depois de registrada. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Filter(name = FiltroEmpresa.NOME)
@Entity
@Table(name = "devolucao_compra")
public class DevolucaoCompra extends BaseEntity {

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pedido_id", nullable = false)
    private PedidoCompra pedido;

    @Column(name = "chave", nullable = false, length = 64)
    private String chave;

    @Column(name = "data_devolucao", nullable = false)
    private LocalDate dataDevolucao;

    @Column(name = "motivo", nullable = false, length = 250)
    private String motivo;

    @Column(name = "usuario_id")
    private Long usuarioId;

    @Column(name = "valor_total", nullable = false, precision = 18, scale = 6)
    private BigDecimal valorTotal;

    @Builder.Default
    @Column(name = "valor_abatido", nullable = false, precision = 18, scale = 6)
    private BigDecimal valorAbatido = BigDecimal.ZERO;

    /** Falso enquanto a saga não conclui; a quantidade já fica reservada. */
    @Builder.Default
    @Column(name = "concluida", nullable = false)
    private boolean concluida = false;

    /** Nulo quando não há processamento em andamento. */
    @Column(name = "iniciada_em")
    private Instant iniciadaEm;

    /** Preenchido quando a devolução foi desfeita (estoque de volta e abatimento estornado). */
    @Column(name = "estornada_em")
    private Instant estornadaEm;

    @Column(name = "motivo_estorno", length = 250)
    private String motivoEstorno;

    @Column(name = "estorno_usuario_id")
    private Long estornoUsuarioId;

    @Builder.Default
    @OneToMany(mappedBy = "devolucao", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    private List<DevolucaoCompraItem> itens = new ArrayList<>();
}
