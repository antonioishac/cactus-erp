package br.com.cactusdigital.erp.loja.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/** Bloco de confiança da home (ex.: "Compra segura", "Troca em 7 dias"). */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Entity
@Table(name = "loja_bloco_confianca")
public class BlocoConfianca extends BaseEntity {

    @Column(name = "loja_id", nullable = false)
    private Long lojaId;

    @Column(name = "icone", nullable = false, length = 30)
    private String icone;

    @Column(name = "titulo", nullable = false, length = 60)
    private String titulo;

    @Column(name = "descricao", length = 160)
    private String descricao;

    @Column(name = "ordem", nullable = false)
    private int ordem;
}
