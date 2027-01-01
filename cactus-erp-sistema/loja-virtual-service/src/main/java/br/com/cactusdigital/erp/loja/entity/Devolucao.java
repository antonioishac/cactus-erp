package br.com.cactusdigital.erp.loja.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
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
@Table(name = "devolucao")
public class Devolucao extends BaseEntity {

    @Column(name = "pedido_id", nullable = false)
    private Long pedidoId;

    @Column(name = "loja_id", nullable = false)
    private Long lojaId;

    @Enumerated(EnumType.STRING)
    @Column(name = "situacao", nullable = false, length = 12)
    private SituacaoDevolucao situacao;

    @Column(name = "motivo", nullable = false, length = 250)
    private String motivo;

    @Column(name = "resposta", length = 250)
    private String resposta;

    @Column(name = "valor_reembolsado", precision = 18, scale = 2)
    private BigDecimal valorReembolsado;

    @Enumerated(EnumType.STRING)
    @Column(name = "forma_reembolso", nullable = false, length = 12)
    @lombok.Builder.Default
    private FormaReembolso formaReembolso = FormaReembolso.DINHEIRO;

    /** Código do cupom, quando a devolução virou vale-troca. */
    @Column(name = "codigo_vale", length = 30)
    private String codigoVale;

    /** Envio do produto novo, na troca. */
    @Column(name = "codigo_rastreio_troca", length = 60)
    private String codigoRastreioTroca;
}
