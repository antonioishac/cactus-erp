package br.com.cactusdigital.erp.cadastro.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Logo da empresa usado no cabeçalho dos relatórios. Uma por empresa (a chave é a própria empresa). */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "empresa_logo")
public class EmpresaLogo {

    @Id
    @Column(name = "empresa_id")
    private Long empresaId;

    @Column(name = "content_type", nullable = false, length = 30)
    private String contentType;

    @Column(name = "conteudo", nullable = false, columnDefinition = "MEDIUMBLOB")
    private byte[] conteudo;

    @Column(name = "atualizado_em", nullable = false)
    private Instant atualizadoEm;
}
