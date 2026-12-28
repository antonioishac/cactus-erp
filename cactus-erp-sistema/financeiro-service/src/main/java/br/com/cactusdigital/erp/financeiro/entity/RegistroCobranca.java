package br.com.cactusdigital.erp.financeiro.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import br.com.cactusdigital.erp.common.domain.FiltroEmpresa;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.Filter;

/** Contato de cobrança feito sobre um título a receber vencido. Histórico: não se edita nem apaga. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Filter(name = FiltroEmpresa.NOME)
@Entity
@Table(name = "registro_cobranca")
public class RegistroCobranca extends BaseEntity {

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "conta_receber_id", nullable = false)
    private Long contaReceberId;

    @Column(name = "data_contato", nullable = false)
    private LocalDate dataContato;

    @Enumerated(EnumType.STRING)
    @Column(name = "canal", nullable = false, length = 15)
    private CanalCobranca canal;

    @Column(name = "observacao", nullable = false, length = 500)
    private String observacao;

    @Column(name = "promessa_para")
    private LocalDate promessaPara;
}
