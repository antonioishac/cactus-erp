package br.com.cactusdigital.erp.fiscal.entity;

import br.com.cactusdigital.erp.common.domain.FiltroEmpresa;
import org.hibernate.annotations.Filter;
import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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

/**
 * Documento transportado (grupo {@code infDoc} do CT-e normal). A SEFAZ rejeita CT-e normal sem ao menos um.
 * Cobre NF-e por chave ({@code infNFe}) e documentos diversos ({@code infOutros}: declaração, dutoviário, CF-e SAT,
 * NFC-e e "outros", este exigindo descrição). NF modelo 1/1A ({@code infNF}) e DC-e ficam fora de escopo.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Filter(name = FiltroEmpresa.NOME, condition = "(:empresaId = 0 or exists (select 1 from cte_cabecalho p where p.id = cte_cabecalho_id and "
        + "(p.empresa_id is null or p.empresa_id = :empresaId)))")
@Entity
@Table(name = "cte_documento_transportado")
public class CteDocumentoTransportado extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cte_cabecalho_id", nullable = false)
    private CteCabecalho cteCabecalho;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo", nullable = false, length = 10)
    private TipoDocumentoTransportado tipo;

    @Column(name = "chave_nfe", length = 44)
    private String chaveNfe;

    /** Código do {@code tpDoc}: 00, 10, 59, 65 ou 99. */
    @Column(name = "tipo_documento", length = 2)
    private String tipoDocumento;

    @Column(name = "descricao", length = 100)
    private String descricao;

    @Column(name = "numero", length = 20)
    private String numero;

    @Column(name = "valor", precision = 18, scale = 2)
    private BigDecimal valor;

    @Column(name = "data_emissao")
    private LocalDate dataEmissao;
}
