package br.com.cactusdigital.erp.mobile.entity;

import br.com.cactusdigital.erp.common.domain.FiltroEmpresa;
import org.hibernate.annotations.Filter;
import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

@Getter
@Setter
@NoArgsConstructor
@SuperBuilder
@Filter(name = FiltroEmpresa.NOME)
@Entity
@Table(name = "tarefa")
public class Tarefa extends BaseEntity {

    public enum Tipo { REPOR, CONTAR, CONFERIR_ENTRADA }

    public enum Status { PENDENTE, CONCLUIDA, CANCELADA }

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Tipo tipo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private Status status;

    @Column(nullable = false, length = 160)
    private String titulo;

    @Column(length = 500)
    private String instrucao;

    /** Códigos aceitos na conclusão, separados por vírgula; vazio = não exige leitura. */
    @Column(length = 500)
    private String codigos;

    @Column(name = "responsavel_id")
    private Long responsavelId;

    @Column(name = "responsavel_nome", length = 120)
    private String responsavelNome;

    private LocalDate prazo;

    @Column(name = "codigo_lido", length = 60)
    private String codigoLido;

    @Column(precision = 15, scale = 3)
    private BigDecimal quantidade;

    @Column(length = 500)
    private String observacao;

    @Column(name = "concluida_em")
    private Instant concluidaEm;

    @Column(name = "concluida_por")
    private Long concluidaPor;

    @Column(name = "tem_foto", nullable = false)
    private boolean temFoto;

    @Version
    private long versao;
}
