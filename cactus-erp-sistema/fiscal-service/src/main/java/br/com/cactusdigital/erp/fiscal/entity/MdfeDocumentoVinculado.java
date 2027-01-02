package br.com.cactusdigital.erp.fiscal.entity;

import br.com.cactusdigital.erp.common.domain.FiltroEmpresa;
import org.hibernate.annotations.Filter;
import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/**
 * Vínculo entre um {@link MdfeCabecalho} e um {@link CteCabecalho} já {@code AUTORIZADA} —
 * um CT-e só pode estar em um MDF-e NÃO cancelado por vez (checado na aplicação; o UNIQUE de
 * banco original saiu na {@code V8}, porque cancelar um MDF-e libera seus CT-e pra um novo
 * manifesto sem apagar o histórico do vínculo antigo). {@code municipioDescarga*} é
 * snapshot resolvido a partir do endereço do destinatário do CT-e no momento da geração do
 * MDF-e — mesmo espírito de outros snapshots já usados no monorepo
 * ({@code ItemPedido.skuSnapshot}), sobrevive mesmo que o cadastro do cliente mude depois.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Filter(name = FiltroEmpresa.NOME, condition = "(:empresaId = 0 or exists (select 1 from mdfe_cabecalho p where p.id = mdfe_cabecalho_id "
        + "and (p.empresa_id is null or p.empresa_id = :empresaId)))")
@Entity
@Table(name = "mdfe_documento_vinculado")
public class MdfeDocumentoVinculado extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "mdfe_cabecalho_id", nullable = false)
    private MdfeCabecalho mdfeCabecalho;

    /** CT-e (prestador de serviço); nulo na carga própria. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cte_cabecalho_id")
    private CteCabecalho cteCabecalho;

    /** NF-e (carga própria); nula quando o documento é um CT-e. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "nota_fiscal_id")
    private NotaFiscalEletronica notaFiscal;

    @Column(name = "municipio_descarga_codigo_ibge")
    private Integer municipioDescargaCodigoIbge;

    @Column(name = "municipio_descarga_nome", length = 60)
    private String municipioDescargaNome;
}
