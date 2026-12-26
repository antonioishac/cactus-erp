package br.com.cactusdigital.erp.financeiro.entity;

import br.com.cactusdigital.erp.common.domain.FiltroEmpresa;
import org.hibernate.annotations.Filter;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Fechamento de um turno de caixa do PDV (registro {@code FECHAMENTO_CAIXA} do sincronizacao-service): totais do turno e
 * resultado da contagem de dinheiro. Só consulta/auditoria — o dinheiro em si já entrou pelos lançamentos de abertura,
 * suprimento, sangria, vendas e conferência. A chave é o id do registro de sincronização (idempotência de graça).
 */
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Filter(name = FiltroEmpresa.NOME)
@Entity
@Table(name = "fechamento_caixa_pdv")
public class FechamentoCaixaPdv {

    @Id
    @Column(name = "registro_id")
    private Long registroId;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "conta_id", nullable = false)
    private Long contaId;

    @Column(name = "data_abertura")
    private LocalDate dataAbertura;

    @Column(name = "data_fechamento", nullable = false)
    private LocalDate dataFechamento;

    @Column(name = "total_venda", nullable = false, precision = 18, scale = 2)
    private BigDecimal totalVenda;

    @Column(name = "total_sangria", nullable = false, precision = 18, scale = 2)
    private BigDecimal totalSangria;

    @Column(name = "total_suprimento", nullable = false, precision = 18, scale = 2)
    private BigDecimal totalSuprimento;

    @Column(name = "valor_fisico_conferido", nullable = false, precision = 18, scale = 2)
    private BigDecimal valorFisicoConferido;

    /** Positivo = sobra, negativo = falta. */
    @Column(name = "valor_divergencia", nullable = false, precision = 18, scale = 2)
    private BigDecimal valorDivergencia;

    @Column(name = "operador", length = 120)
    private String operador;
}
