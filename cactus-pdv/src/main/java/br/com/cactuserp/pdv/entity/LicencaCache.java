package br.com.cactuserp.pdv.entity;

import lombok.Getter;
import lombok.Setter;
import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * Cache local do último contato bem-sucedido com o endpoint de
 * licenciamento da retaguarda (Cactus ERP).
 *
 * <p>Mapeia {@code LICENCA_CACHE}. Histórico append-only — {@code LicencaService}
 * sempre lê a linha mais recente. Ver {@code LICENCIAMENTO.md} na raiz do
 * projeto para o desenho completo do fluxo online/offline e da janela de
 * tolerância.
 */
@Entity
@Table(name = "LICENCA_CACHE")
@Getter
@Setter
public class LicencaCache {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID")
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "PLANO_SITUACAO", length = 1, nullable = false, columnDefinition = "CHAR(1)")
    private PlanoSituacao planoSituacao;

    @Column(name = "DATA_HORA_VERIFICACAO", nullable = false)
    private LocalDateTime dataHoraVerificacao;

    @Enumerated(EnumType.STRING)
    @Column(name = "ORIGEM", length = 1, nullable = false, columnDefinition = "CHAR(1)")
    private OrigemLicencaCache origem;

    /**
     * Situação vigente imediatamente antes deste registro (última linha
     * conhecida de {@link LicencaCache}, qualquer origem). {@code null}
     * apenas na própria primeira linha já gravada na tabela.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "SITUACAO_ANTERIOR", length = 1, columnDefinition = "CHAR(1)")
    private PlanoSituacao situacaoAnterior;

    /** Hostname do dispositivo que originou a verificação (auditoria por máquina). */
    @Column(name = "DISPOSITIVO", length = 100)
    private String dispositivo;

    public LicencaCache() {}
}
