package br.com.cactusdigital.erp.agentes.entity;

import br.com.cactusdigital.erp.agentes.qualidade.ProblemaQualidade;
import br.com.cactusdigital.erp.agentes.qualidade.ProblemaQualidade.Campo;
import br.com.cactusdigital.erp.agentes.qualidade.ProblemaQualidade.Origem;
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

/** Problema de qualidade achado num produto, com a correção sugerida (quando há) e a decisão humana. */
@Getter
@Setter
@NoArgsConstructor
@SuperBuilder
@Entity
@Table(name = "qualidade_sugestao")
public class QualidadeSugestao extends BaseEntity {

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "execucao_id")
    private Long execucaoId;

    @Column(name = "produto_id", nullable = false)
    private Long produtoId;

    @Column(name = "produto_nome", nullable = false)
    private String produtoNome;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private ProblemaQualidade tipo;

    /** Campo do cadastro que a correção altera; nulo quando só há sinalização (duplicados, GTIN sem conserto). */
    @Enumerated(EnumType.STRING)
    @Column(length = 12)
    private Campo campo;

    @Column(name = "valor_atual")
    private String valorAtual;

    @Column(name = "valor_sugerido")
    private String valorSugerido;

    /** Id da unidade, marca, subgrupo ou NCM sugerido (o que o cadastro espera ao aplicar). */
    @Column(name = "id_sugerido")
    private Long idSugerido;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 8)
    private Origem origem;

    /** Ids dos produtos parecidos (duplicados), separados por vírgula. */
    @Column(length = 255)
    private String relacionados;

    @Column(nullable = false, length = 600)
    private String justificativa;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private SituacaoSugestao situacao;

    @Column(name = "decidido_por", length = 100)
    private String decididoPor;

    @Column(name = "decidido_em")
    private Instant decididoEm;

    @Column(length = 500)
    private String motivo;

    /** Última falha ao aplicar no cadastro (a sugestão continua PROPOSTA e pode ser tentada de novo). */
    @Column(name = "erro_aplicacao", length = 500)
    private String erroAplicacao;

    /** Há o que aplicar no cadastro (duplicados e GTIN sem conserto só se dispensam). */
    public boolean aplicavel() {
        return campo != null && valorSugerido != null && (idSugerido != null || campo == Campo.GTIN || campo == Campo.NOME);
    }
}
