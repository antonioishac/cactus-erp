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
import lombok.ToString;
import lombok.experimental.SuperBuilder;

/** Chave de IA em nuvem da própria empresa (BYOK). A chave só existe cifrada; nunca aparece em log nem em resposta. */
@Getter
@Setter
@NoArgsConstructor
@SuperBuilder
@ToString(onlyExplicitlyIncluded = true)
@Entity
@Table(name = "agente_credencial")
public class AgenteCredencial extends BaseEntity {

    @ToString.Include
    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @ToString.Include
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ProvedorIa provedor;

    @Column(name = "url_base", length = 300)
    private String urlBase;

    @Column(nullable = false, length = 100)
    private String modelo;

    /** {@code v1:} + Base64(IV + texto cifrado + tag GCM). */
    @Column(name = "chave_cifrada", nullable = false, length = 1500)
    private String chaveCifrada;

    @Column(name = "chave_ultimos4", nullable = false, length = 4)
    private String chaveUltimos4;

    @Column(nullable = false)
    private boolean ativa;

    /** Mês (AAAA-MM, UTC) a que os contadores abaixo se referem. */
    @Column(name = "mes_referencia", length = 7)
    private String mesReferencia;

    @Column(name = "tokens_entrada_mes", nullable = false)
    private long tokensEntradaMes;

    @Column(name = "tokens_saida_mes", nullable = false)
    private long tokensSaidaMes;

    @Column(name = "ultimo_teste_em")
    private Instant ultimoTesteEm;

    @Column(name = "ultimo_teste_ok")
    private Boolean ultimoTesteOk;
}
