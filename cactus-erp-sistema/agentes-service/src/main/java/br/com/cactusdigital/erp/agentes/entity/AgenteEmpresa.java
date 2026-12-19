package br.com.cactusdigital.erp.agentes.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/** Chave geral da IA por empresa: o plano pode ser vendido com ou sem IA, e sem este "liga" nenhum agente roda. */
@Getter
@Setter
@NoArgsConstructor
@SuperBuilder
@Entity
@Table(name = "agente_empresa")
public class AgenteEmpresa extends BaseEntity {

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "ia_habilitada", nullable = false)
    private boolean iaHabilitada;

    @Enumerated(EnumType.STRING)
    @Column(name = "perfil_padrao", nullable = false, length = 10)
    private PerfilModelo perfilPadrao;

    /** Teto de tokens por mês (entrada + saída); nulo = sem limite. */
    @Column(name = "limite_mensal_tokens")
    private Long limiteMensalTokens;
}
