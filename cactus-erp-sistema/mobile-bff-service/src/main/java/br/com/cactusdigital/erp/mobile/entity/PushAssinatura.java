package br.com.cactusdigital.erp.mobile.entity;

import br.com.cactusdigital.erp.common.domain.FiltroEmpresa;
import org.hibernate.annotations.Filter;
import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/** Um navegador/aparelho que aceitou receber avisos de push de uma empresa. */
@Getter
@Setter
@NoArgsConstructor
@SuperBuilder
@Filter(name = FiltroEmpresa.NOME)
@Entity
@Table(name = "push_assinatura")
public class PushAssinatura extends BaseEntity {

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "usuario_id", nullable = false)
    private Long usuarioId;

    @Column(name = "endpoint_hash", nullable = false, length = 64)
    private String endpointHash;

    @Column(nullable = false, length = 1000)
    private String endpoint;

    @Column(name = "chave_p256dh", nullable = false, length = 200)
    private String chaveP256dh;

    @Column(name = "segredo_auth", nullable = false, length = 100)
    private String segredoAuth;
}
