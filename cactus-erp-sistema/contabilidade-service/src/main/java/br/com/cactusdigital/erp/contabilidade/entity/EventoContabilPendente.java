package br.com.cactusdigital.erp.contabilidade.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import br.com.cactusdigital.erp.common.domain.FiltroEmpresa;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.Filter;

/** Evento de negócio que o motor não conseguiu contabilizar; some quando o lançamento é gerado. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Filter(name = FiltroEmpresa.NOME)
@Entity
@Table(name = "evento_contabil_pendente")
public class EventoContabilPendente extends BaseEntity {

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Enumerated(EnumType.STRING)
    @Column(name = "evento", nullable = false, length = 40)
    private EventoContabil evento;

    @Column(name = "origem_id", nullable = false)
    private Long origemId;

    @Column(name = "valor", nullable = false, precision = 18, scale = 6)
    private BigDecimal valor;

    @Column(name = "data_lancamento", nullable = false)
    private LocalDate dataLancamento;

    @Column(name = "numero_documento", length = 30)
    private String numeroDocumento;

    @Column(name = "principal", precision = 18, scale = 6)
    private BigDecimal principal;

    @Column(name = "juros", precision = 18, scale = 6)
    private BigDecimal juros;

    @Column(name = "multa", precision = 18, scale = 6)
    private BigDecimal multa;

    @Column(name = "desconto", precision = 18, scale = 6)
    private BigDecimal desconto;

    @Column(name = "motivo", nullable = false, length = 250)
    private String motivo;

    @Column(name = "tentativas", nullable = false)
    private int tentativas;

    /** Origem estornada ou descartada: nunca mais é contabilizada. */
    @Column(name = "cancelado", nullable = false)
    private boolean cancelado;
}
