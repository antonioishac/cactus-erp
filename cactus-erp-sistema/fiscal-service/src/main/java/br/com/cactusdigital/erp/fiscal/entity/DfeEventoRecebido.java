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

/** Evento de NF-e (resEvento/procEventoNFe) recebido pela distribuição DF-e; idempotente por NSU. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Filter(name = FiltroEmpresa.NOME)
@Entity
@Table(name = "dfe_evento_recebido")
public class DfeEventoRecebido extends BaseEntity {

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Enumerated(EnumType.STRING)
    @Column(name = "ambiente", nullable = false, length = 12)
    private AmbienteFiscal ambiente;

    @Column(name = "nsu", nullable = false, length = 15)
    private String nsu;

    @Column(name = "chave_acesso", nullable = false, length = 44, columnDefinition = "CHAR(44)")
    private String chaveAcesso;

    @Column(name = "tipo_evento", nullable = false, length = 6)
    private String tipoEvento;

    @Column(name = "sequencia", nullable = false)
    private Short sequencia;

    @Column(name = "descricao", length = 100)
    private String descricao;

    @Column(name = "data_evento")
    private Instant dataEvento;

    @Column(name = "protocolo", length = 20)
    private String protocolo;

    @Basic(fetch = FetchType.LAZY)
    @Column(name = "xml", columnDefinition = "TEXT")
    private String xml;
}
