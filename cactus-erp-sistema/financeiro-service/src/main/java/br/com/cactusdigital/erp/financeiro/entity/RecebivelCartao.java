package br.com.cactusdigital.erp.financeiro.entity;

import br.com.cactusdigital.erp.common.domain.FiltroEmpresa;
import org.hibernate.annotations.Filter;
import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/** Uma parcela a receber da adquirente (cartão de crédito/débito ou PIX) de uma venda do PDV. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Filter(name = FiltroEmpresa.NOME)
@Entity
@Table(name = "recebivel_cartao")
public class RecebivelCartao extends BaseEntity {

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    /** {@code RegistroSincronizacao.id} da venda do PDV — vínculo com a venda no vendas-service. */
    @Column(name = "venda_registro_id", nullable = false)
    private Long vendaRegistroId;

    @Column(name = "pdv_dispositivo_id", nullable = false, length = 30)
    private String pdvDispositivoId;

    @Column(name = "tef_transacao_id", nullable = false, length = 40)
    private String tefTransacaoId;

    @Column(name = "parcela", nullable = false)
    private int parcela;

    @Column(name = "total_parcelas", nullable = false)
    private int totalParcelas;

    @Enumerated(EnumType.STRING)
    @Column(name = "modalidade", nullable = false, length = 10)
    private ModalidadeRecebivel modalidade;

    @Column(name = "bandeira", length = 30)
    private String bandeira;

    @Column(name = "adquirente", length = 10)
    private String adquirente;

    @Column(name = "nsu", length = 30)
    private String nsu;

    @Column(name = "autorizacao", length = 20)
    private String autorizacao;

    @Column(name = "descricao", length = 150)
    private String descricao;

    @Column(name = "data_venda", nullable = false)
    private LocalDate dataVenda;

    @Column(name = "data_vencimento", nullable = false)
    private LocalDate dataVencimento;

    @Column(name = "valor_bruto", nullable = false, precision = 18, scale = 2)
    private BigDecimal valorBruto;

    @Column(name = "percentual_taxa", nullable = false, precision = 8, scale = 4)
    private BigDecimal percentualTaxa;

    @Column(name = "valor_taxa", nullable = false, precision = 18, scale = 2)
    private BigDecimal valorTaxa;

    @Column(name = "valor_liquido", nullable = false, precision = 18, scale = 2)
    private BigDecimal valorLiquido;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "situacao", nullable = false, length = 12)
    private SituacaoRecebivel situacao = SituacaoRecebivel.A_RECEBER;

    @Column(name = "data_recebimento")
    private LocalDate dataRecebimento;

    @Column(name = "valor_recebido", precision = 18, scale = 2)
    private BigDecimal valorRecebido;

    @Column(name = "conta_bancaria_id")
    private Long contaBancariaId;

    @Column(name = "observacao_baixa", length = 250)
    private String observacaoBaixa;

    @Builder.Default
    @Column(name = "conciliado", nullable = false)
    private boolean conciliado = false;

    @Column(name = "data_conciliacao")
    private LocalDate dataConciliacao;

    @Column(name = "referencia_conciliacao", length = 100)
    private String referenciaConciliacao;

    @Column(name = "data_cancelamento")
    private Instant dataCancelamento;

    @Column(name = "registro_cancelamento_id")
    private Long registroCancelamentoId;
}
