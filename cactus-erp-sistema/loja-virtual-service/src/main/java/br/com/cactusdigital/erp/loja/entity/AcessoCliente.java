package br.com.cactusdigital.erp.loja.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Entity
@Table(name = "acesso_cliente")
public class AcessoCliente extends BaseEntity {

    @Column(name = "cliente_loja_id", nullable = false)
    private Long clienteLojaId;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo", nullable = false, length = 8)
    private TipoAcesso tipo;

    @Column(name = "token_hash", nullable = false, length = 64, columnDefinition = "char(64)")
    private String tokenHash;

    @Column(name = "expira_em", nullable = false)
    private Instant expiraEm;

    @Column(name = "encerrado_em")
    private Instant encerradoEm;

    /** Só em LINK: hash do código de 6 dígitos enviado junto. */
    @Column(name = "codigo_hash", length = 64, columnDefinition = "char(64)")
    private String codigoHash;

    @lombok.Builder.Default
    @Column(name = "tentativas", nullable = false)
    private int tentativas = 0;
}
