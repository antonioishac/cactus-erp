package br.com.cactusdigital.erp.mobile.entity;

import br.com.cactusdigital.erp.common.domain.FiltroEmpresa;
import org.hibernate.annotations.Filter;
import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/** Um alerta visto por usuários da empresa; identificado por (empresa, tipo, chave) e reaberto se reaparecer. */
@Getter
@Setter
@NoArgsConstructor
@SuperBuilder
@Filter(name = FiltroEmpresa.NOME)
@Entity
@Table(name = "alerta_historico")
public class AlertaHistorico extends BaseEntity {

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(nullable = false, length = 60)
    private String tipo;

    @Column(nullable = false, length = 120)
    private String chave;

    @Column(nullable = false, length = 200)
    private String titulo;

    @Column(length = 500)
    private String detalhe;

    @Column(nullable = false)
    private boolean grave;

    @Column(name = "primeira_ocorrencia", nullable = false)
    private Instant primeiraOcorrencia;

    @Column(name = "ultima_ocorrencia", nullable = false)
    private Instant ultimaOcorrencia;

    @Column(name = "resolvido_em")
    private Instant resolvidoEm;
}
