package br.com.cactusdigital.erp.fiscal.entity;

import br.com.cactusdigital.erp.common.domain.FiltroEmpresa;
import org.hibernate.annotations.Filter;
import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.Basic;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/**
 * Último NSU consumido e bloqueio de nova consulta, por empresa+ambiente. É a defesa contra o consumo indevido
 * (cStat 656): enquanto {@code proximaConsultaApos} não passou, nenhuma consulta é enviada à SEFAZ.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Filter(name = FiltroEmpresa.NOME)
@Entity
@Table(name = "dfe_controle_nsu")
public class DfeControleNsu extends BaseEntity {

    public static final String NSU_INICIAL = "000000000000000";

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Enumerated(EnumType.STRING)
    @Column(name = "ambiente", nullable = false, length = 12)
    private AmbienteFiscal ambiente;

    @Builder.Default
    @Column(name = "ultimo_nsu", nullable = false, length = 15)
    private String ultimoNsu = NSU_INICIAL;

    @Column(name = "maximo_nsu", length = 15)
    private String maximoNsu;

    @Column(name = "ultimo_codigo_status", length = 3)
    private String ultimoCodigoStatus;

    @Column(name = "ultimo_motivo", length = 255)
    private String ultimoMotivo;

    @Column(name = "ultima_consulta")
    private Instant ultimaConsulta;

    @Column(name = "proxima_consulta_apos")
    private Instant proximaConsultaApos;

    @Builder.Default
    @Column(name = "agendamento_ativo", nullable = false)
    private boolean agendamentoAtivo = false;

    public boolean bloqueadoEm(Instant agora) {
        return proximaConsultaApos != null && agora.isBefore(proximaConsultaApos);
    }
}
