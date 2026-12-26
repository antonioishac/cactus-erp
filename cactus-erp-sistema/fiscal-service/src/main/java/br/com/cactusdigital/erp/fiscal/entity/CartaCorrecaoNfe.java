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
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/** Carta de Correção (evento 110110) de uma NF-e autorizada. Tentativas rejeitadas também ficam registradas. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Filter(name = FiltroEmpresa.NOME, condition = "(:empresaId = 0 or exists (select 1 from nota_fiscal_eletronica p where p.id = "
        + "nota_fiscal_id and (p.empresa_id is null or p.empresa_id = :empresaId)))")
@Entity
@Table(name = "carta_correcao_nfe")
public class CartaCorrecaoNfe extends BaseEntity {

    @Column(name = "nota_fiscal_id", nullable = false)
    private Long notaFiscalId;

    /** nSeqEvento: 1 a 20, só avança com carta homologada. */
    @Column(name = "sequencia", nullable = false)
    private Short sequencia;

    @Column(name = "texto", nullable = false, length = 1000)
    private String texto;

    @Enumerated(EnumType.STRING)
    @Column(name = "situacao", nullable = false, length = 15)
    private SituacaoCartaCorrecao situacao;

    @Column(name = "protocolo", length = 20)
    private String protocolo;

    @Column(name = "codigo_status_sefaz", length = 3)
    private String codigoStatusSefaz;

    @Column(name = "mensagem_sefaz", length = 500)
    private String mensagemSefaz;

    @Column(name = "data_registro")
    private Instant dataRegistro;

    @Basic(fetch = FetchType.LAZY)
    @Column(name = "xml_evento", columnDefinition = "TEXT")
    private String xmlEvento;
}
