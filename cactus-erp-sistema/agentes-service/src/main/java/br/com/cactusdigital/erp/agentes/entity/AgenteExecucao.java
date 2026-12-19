package br.com.cactusdigital.erp.agentes.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/** Uma rodada de um agente numa empresa, com o custo em tokens (base do limite mensal e do preço do add-on). */
@Getter
@Setter
@NoArgsConstructor
@SuperBuilder
@Entity
@Table(name = "agente_execucao")
public class AgenteExecucao extends BaseEntity {

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(nullable = false, length = 40)
    private String agente;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private SituacaoExecucao situacao;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private OrigemExecucao origem;

    @Enumerated(EnumType.STRING)
    @Column(name = "perfil_modelo", length = 10)
    private PerfilModelo perfilModelo;

    @Column(nullable = false)
    private Instant inicio;

    private Instant fim;

    @Column(name = "itens_analisados", nullable = false)
    private int itensAnalisados;

    @Column(name = "propostas_geradas", nullable = false)
    private int propostasGeradas;

    @Column(name = "tokens_entrada", nullable = false)
    private long tokensEntrada;

    @Column(name = "tokens_saida", nullable = false)
    private long tokensSaida;

    @Column(length = 500)
    private String resumo;

    @Column(length = 500)
    private String erro;
}
