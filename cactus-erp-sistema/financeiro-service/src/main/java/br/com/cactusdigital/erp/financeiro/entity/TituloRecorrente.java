package br.com.cactusdigital.erp.financeiro.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import br.com.cactusdigital.erp.common.domain.FiltroEmpresa;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.Filter;
import br.com.cactusdigital.erp.financeiro.dto.TipoTituloRelatorio;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.math.BigDecimal;

/** Modelo de um título que se repete todo mês (aluguel, assinatura). */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Filter(name = FiltroEmpresa.NOME)
@Entity
@Table(name = "titulo_recorrente")
public class TituloRecorrente extends BaseEntity {

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo", nullable = false, length = 10)
    private TipoTituloRelatorio tipo;

    @Column(name = "pessoa_id", nullable = false)
    private Long pessoaId;

    @Column(name = "natureza_financeira_id", nullable = false)
    private Long naturezaFinanceiraId;

    @Column(name = "tipo_documento_id", nullable = false)
    private Long tipoDocumentoId;

    @Column(name = "descricao", nullable = false, length = 250)
    private String descricao;

    @Column(name = "valor", nullable = false, precision = 18, scale = 6)
    private BigDecimal valor;

    @Column(name = "dia_vencimento", nullable = false)
    private int diaVencimento;

    @Column(name = "inicio", nullable = false)
    private LocalDate inicio;

    @Column(name = "fim")
    private LocalDate fim;

    @Column(name = "ativo", nullable = false)
    private boolean ativo;
}
