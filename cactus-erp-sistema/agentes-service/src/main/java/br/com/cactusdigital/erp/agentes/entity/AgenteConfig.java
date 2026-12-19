package br.com.cactusdigital.erp.agentes.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/** Ajuste de um agente numa empresa: ligado/desligado, política, confiança mínima e modelo. */
@Getter
@Setter
@NoArgsConstructor
@SuperBuilder
@Entity
@Table(name = "agente_config")
public class AgenteConfig extends BaseEntity {

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(nullable = false, length = 40)
    private String agente;

    @Column(nullable = false)
    private boolean ativo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PoliticaAgente politica;

    @Column(name = "confianca_minima", nullable = false, precision = 4, scale = 3)
    private BigDecimal confiancaMinima;

    /** Nulo = usa o perfil padrão da empresa. */
    @Enumerated(EnumType.STRING)
    @Column(name = "perfil_modelo", length = 10)
    private PerfilModelo perfilModelo;
}
