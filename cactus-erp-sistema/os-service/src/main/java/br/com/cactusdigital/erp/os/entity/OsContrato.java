package br.com.cactusdigital.erp.os.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/** Contrato de manutenção preventiva: a cada {@code intervaloMeses} vence uma nova OS. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@org.hibernate.annotations.Filter(name = br.com.cactusdigital.erp.common.domain.FiltroEmpresa.NOME)
@Entity
@Table(name = "os_contrato")
public class OsContrato extends BaseEntity {

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "cliente_id", nullable = false)
    private Long clienteId;

    @Column(name = "colaborador_id")
    private Long colaboradorId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "os_status_id", nullable = false)
    private OsStatus osStatus;

    @Column(name = "descricao", nullable = false, length = 250)
    private String descricao;

    @Column(name = "valor", nullable = false, precision = 18, scale = 6)
    private BigDecimal valor;

    @Column(name = "intervalo_meses", nullable = false)
    private int intervaloMeses;

    @Column(name = "proxima_data", nullable = false)
    private LocalDate proximaData;

    @Column(name = "ativo", nullable = false)
    private boolean ativo;
}
