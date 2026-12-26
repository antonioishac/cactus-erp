package br.com.cactusdigital.erp.financeiro.entity;

import br.com.cactusdigital.erp.common.domain.FiltroEmpresa;
import org.hibernate.annotations.Filter;
import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.Locale;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/**
 * Taxa (MDR) e prazo de repasse da adquirente, por empresa × bandeira × modalidade. {@code bandeira = "TODAS"} é a
 * taxa padrão da empresa para a modalidade. Sem registro, o recebível sai com taxa 0 e prazo padrão.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Filter(name = FiltroEmpresa.NOME)
@Entity
@Table(name = "taxa_adquirencia")
public class TaxaAdquirencia extends BaseEntity {

    public static final String BANDEIRA_PADRAO = "TODAS";

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Builder.Default
    @Column(name = "bandeira", nullable = false, length = 30)
    private String bandeira = BANDEIRA_PADRAO;

    @Enumerated(EnumType.STRING)
    @Column(name = "modalidade", nullable = false, length = 10)
    private ModalidadeRecebivel modalidade;

    @Column(name = "percentual_taxa", nullable = false, precision = 8, scale = 4)
    private BigDecimal percentualTaxa;

    /** Nulo = prazo padrão da modalidade (crédito 30 × parcela, débito 1, PIX 0). */
    @Column(name = "prazo_dias")
    private Integer prazoDias;

    @Builder.Default
    @Column(name = "ativo", nullable = false)
    private boolean ativo = true;

    /** Maiúsculas, sem espaços nas pontas, máx. 30; vazio vira {@link #BANDEIRA_PADRAO}. */
    public static String normalizarBandeira(String bandeira) {
        if (bandeira == null || bandeira.isBlank()) {
            return BANDEIRA_PADRAO;
        }
        String n = bandeira.trim().toUpperCase(Locale.ROOT);
        return n.length() <= 30 ? n : n.substring(0, 30);
    }
}
