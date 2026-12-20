package br.com.cactusdigital.erp.loja.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import br.com.cactusdigital.erp.common.domain.Situacao;
import jakarta.persistence.*;
import java.math.BigDecimal;
import lombok.*;
import lombok.experimental.SuperBuilder;

/** Página institucional (Sobre, Trocas, Privacidade...) em texto puro. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Entity
@Table(name = "loja_pagina")
public class PaginaLoja extends BaseEntity {

    @Column(name = "loja_id", nullable = false)
    private Long lojaId;

    @Column(name = "slug", nullable = false, length = 80)
    private String slug;

    @Column(name = "titulo", nullable = false, length = 120)
    private String titulo;

    @Column(name = "conteudo", nullable = false)
    private String conteudo;

    @Builder.Default
    @Column(name = "situacao", nullable = false)
    private Situacao situacao = Situacao.ATIVO;

}
