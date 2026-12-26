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
import java.math.BigDecimal;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/** NF-e recebida pela distribuição DF-e (resumo ou completa), uma linha por empresa+ambiente+chave. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Filter(name = FiltroEmpresa.NOME)
@Entity
@Table(name = "dfe_documento_recebido")
public class DfeDocumentoRecebido extends BaseEntity {

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Enumerated(EnumType.STRING)
    @Column(name = "ambiente", nullable = false, length = 12)
    private AmbienteFiscal ambiente;

    @Column(name = "chave_acesso", nullable = false, length = 44, columnDefinition = "CHAR(44)")
    private String chaveAcesso;

    @Column(name = "nsu", nullable = false, length = 15)
    private String nsu;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_conteudo", nullable = false, length = 10)
    private TipoConteudoDfe tipoConteudo;

    @Column(name = "cnpj_emitente", length = 14)
    private String cnpjEmitente;

    @Column(name = "nome_emitente", length = 100)
    private String nomeEmitente;

    @Column(name = "inscricao_estadual", length = 20)
    private String inscricaoEstadual;

    @Column(name = "data_emissao")
    private Instant dataEmissao;

    @Column(name = "valor_total", precision = 15, scale = 2)
    private BigDecimal valorTotal;

    @Enumerated(EnumType.STRING)
    @Column(name = "situacao_nfe", length = 10)
    private SituacaoNfeRecebida situacaoNfe;

    @Column(name = "protocolo", length = 20)
    private String protocolo;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "situacao_manifestacao", nullable = false, length = 15)
    private SituacaoManifestacaoDfe situacaoManifestacao = SituacaoManifestacaoDfe.NAO_MANIFESTADA;

    @Basic(fetch = FetchType.LAZY)
    @Column(name = "xml", columnDefinition = "MEDIUMTEXT")
    private String xml;
}
