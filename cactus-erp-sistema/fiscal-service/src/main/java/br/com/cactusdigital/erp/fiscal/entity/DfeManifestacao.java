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

/** Tentativa de manifestação do destinatário. Rejeitadas ficam registradas (auditoria) mas não travam nova tentativa. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Filter(name = FiltroEmpresa.NOME)
@Entity
@Table(name = "dfe_manifestacao")
public class DfeManifestacao extends BaseEntity {

    @Column(name = "documento_id", nullable = false)
    private Long documentoId;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Enumerated(EnumType.STRING)
    @Column(name = "ambiente", nullable = false, length = 12)
    private AmbienteFiscal ambiente;

    @Column(name = "chave_acesso", nullable = false, length = 44, columnDefinition = "CHAR(44)")
    private String chaveAcesso;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_evento", nullable = false, length = 15)
    private TipoManifestacao tipo;

    @Column(name = "justificativa", length = 255)
    private String justificativa;

    @Enumerated(EnumType.STRING)
    @Column(name = "situacao", nullable = false, length = 10)
    private SituacaoRegistroManifestacao situacao;

    /** 1 quando REGISTRADA, nulo quando REJEITADA: o índice único (chave, tipo, registrada) só vale para as registradas. */
    @Column(name = "registrada")
    private Short registrada;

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
