package br.com.cactusdigital.erp.fiscal.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import br.com.cactusdigital.erp.common.domain.FiltroEmpresa;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.Filter;

/** Preferência de documento da venda online dentro da UF. {@code lojaId} 0 e {@code ufDestino} vazia valem para todas. */
@Getter
@Setter
@NoArgsConstructor
@SuperBuilder
@Filter(name = FiltroEmpresa.NOME)
@Entity
@Table(name = "documento_venda_online")
public class DocumentoVendaOnline extends BaseEntity {

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "loja_id", nullable = false)
    private Long lojaId;

    @Column(name = "uf_destino", nullable = false, length = 2)
    private String ufDestino;

    @Enumerated(EnumType.STRING)
    @Column(name = "modelo", nullable = false, length = 4)
    private ModeloVendaOnline modelo;
}
