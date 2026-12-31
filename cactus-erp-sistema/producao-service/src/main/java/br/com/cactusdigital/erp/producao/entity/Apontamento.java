package br.com.cactusdigital.erp.producao.entity;

import br.com.cactusdigital.erp.common.domain.FiltroEmpresa;
import org.hibernate.annotations.Filter;
import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@Filter(name = FiltroEmpresa.NOME, condition = "(:empresaId = 0 or exists (select 1 from ordem_producao p where p.id = ordem_id and "
        + "(p.empresa_id is null or p.empresa_id = :empresaId)))")
@Entity
@Table(name = "apontamento")
public class Apontamento extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ordem_id", nullable = false)
    private OrdemProducao ordem;

    /** Chave de idempotência informada por quem aponta. */
    @Column(name = "chave", nullable = false, length = 64)
    private String chave;

    @Column(name = "quantidade_boa", nullable = false, precision = 18, scale = 6)
    private BigDecimal quantidadeBoa;

    @Column(name = "quantidade_refugo", nullable = false, precision = 18, scale = 6)
    private BigDecimal quantidadeRefugo;

    @Column(name = "motivo_refugo", length = 250)
    private String motivoRefugo;

    @Column(name = "custo_material", nullable = false, precision = 18, scale = 6)
    private BigDecimal custoMaterial = BigDecimal.ZERO;

    @Column(name = "custo_completo", nullable = false)
    private boolean custoCompleto = true;

    @Enumerated(EnumType.STRING)
    @Column(name = "situacao", nullable = false, length = 15)
    private SituacaoApontamento situacao = SituacaoApontamento.PENDENTE;

    @Column(name = "mensagem", length = 500)
    private String mensagem;

    /** Preenchido quando a contabilidade não lançou (sem regra, indisponível etc.). */
    @Column(name = "aviso_contabil", length = 500)
    private String avisoContabil;

    /** Próximo envio à contabilidade; {@code null} quando não há nada a reenviar. */
    @Column(name = "contabil_proxima")
    private java.time.Instant contabilProxima;

    @Column(name = "contabil_tentativas", nullable = false)
    private int contabilTentativas;

    @Column(name = "lote_codigo", length = 60)
    private String loteCodigo;

    @Column(name = "lote_validade")
    private LocalDate loteValidade;

    @Column(name = "lote_id")
    private Long loteId;

    @Column(name = "movimento_entrada_id")
    private Long movimentoEntradaId;

    @OneToMany(mappedBy = "apontamento", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<ApontamentoConsumo> consumos = new ArrayList<>();

    @OneToMany(mappedBy = "apontamento", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    @org.hibernate.annotations.BatchSize(size = 100)
    private List<ApontamentoCoproduto> coprodutos = new ArrayList<>();

    public void adicionarCoproduto(Long produtoId, BigDecimal quantidade, BigDecimal percentualCusto) {
        ApontamentoCoproduto coproduto = new ApontamentoCoproduto();
        coproduto.setApontamento(this);
        coproduto.setProdutoId(produtoId);
        coproduto.setQuantidade(quantidade);
        coproduto.setPercentualCusto(percentualCusto);
        coprodutos.add(coproduto);
    }

    /** Custo que fica no produto da ordem: material e operação menos a parte dos coprodutos. */
    public BigDecimal custoPrincipal() {
        BigDecimal total = custoMaterial.add(custoOperacao);
        BigDecimal percentual = coprodutos.stream().map(ApontamentoCoproduto::getPercentualCusto)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return total.subtract(total.multiply(percentual).movePointLeft(2)).setScale(6, java.math.RoundingMode.HALF_UP);
    }

    public void adicionarConsumo(Long produtoId, BigDecimal quantidade) {
        ApontamentoConsumo consumo = new ApontamentoConsumo();
        consumo.setApontamento(this);
        consumo.setProdutoId(produtoId);
        consumo.setQuantidade(quantidade);
        consumos.add(consumo);
    }

    @OneToMany(mappedBy = "apontamento", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<ApontamentoHora> horas = new ArrayList<>();

    @Column(name = "custo_operacao", nullable = false, precision = 18, scale = 6)
    private BigDecimal custoOperacao = BigDecimal.ZERO;

    public void adicionarHora(CentroTrabalho centro, BigDecimal minutos, BigDecimal custoHora, BigDecimal maquinaHora,
            BigDecimal indiretoHora) {
        ApontamentoHora hora = new ApontamentoHora();
        hora.setApontamento(this);
        hora.setCentro(centro);
        hora.setMinutos(minutos);
        hora.setCustoHora(custoHora);
        hora.setCustoMaquinaHora(maquinaHora);
        hora.setCustoIndiretoHora(indiretoHora);
        horas.add(hora);
    }
}
