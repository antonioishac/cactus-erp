package br.com.cactusdigital.erp.estoque.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Visão salva da central de relatórios. {@code configuracao} é o JSON da tela, opaco para o servidor. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "visao_relatorio")
public class VisaoRelatorio extends BaseEntity {

    @Column(name = "empresa_id", nullable = false, updatable = false)
    private Long empresaId;

    @Column(name = "usuario_id", nullable = false, updatable = false)
    private Long usuarioId;

    @Column(name = "modelo", nullable = false, length = 40)
    private String modelo;

    @Column(name = "nome", nullable = false, length = 80)
    private String nome;

    @Column(name = "compartilhada", nullable = false)
    private boolean compartilhada;

    @Column(name = "favorita", nullable = false)
    private boolean favorita;

    @Column(name = "configuracao", nullable = false, length = 4000)
    private String configuracao;
}
