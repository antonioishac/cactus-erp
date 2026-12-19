package br.com.cactusdigital.erp.agentes.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/** Arquivo gerado pelo agente (foto tratada), guardado até a decisão para servir de pré-visualização. */
@Getter
@Setter
@NoArgsConstructor
@SuperBuilder
@Entity
@Table(name = "agente_proposta_anexo")
public class AgentePropostaAnexo extends BaseEntity {

    @Column(name = "proposta_id", nullable = false)
    private Long propostaId;

    @Column(name = "content_type", nullable = false, length = 60)
    private String contentType;

    @Column(nullable = false, columnDefinition = "MEDIUMBLOB")
    private byte[] conteudo;
}
