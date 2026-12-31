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
@Filter(name = FiltroEmpresa.NOME)
@Entity
@Table(name = "ordem_producao")
public class OrdemProducao extends BaseEntity {

    @Column(name = "empresa_id", nullable = false, updatable = false)
    private Long empresaId;

    @Column(name = "ficha_id", nullable = false, updatable = false)
    private Long fichaId;

    @Column(name = "produto_id", nullable = false, updatable = false)
    private Long produtoId;

    @Column(name = "deposito_insumo_id", nullable = false)
    private Long depositoInsumoId;

    @Column(name = "deposito_acabado_id", nullable = false)
    private Long depositoAcabadoId;

    @Column(name = "quantidade_planejada", nullable = false, precision = 18, scale = 6)
    private BigDecimal quantidadePlanejada;

    @Column(name = "quantidade_produzida", nullable = false, precision = 18, scale = 6)
    private BigDecimal quantidadeProduzida = BigDecimal.ZERO;

    @Column(name = "quantidade_refugo", nullable = false, precision = 18, scale = 6)
    private BigDecimal quantidadeRefugo = BigDecimal.ZERO;

    @Column(name = "custo_previsto_unitario", precision = 18, scale = 6)
    private BigDecimal custoPrevistoUnitario;

    @Enumerated(EnumType.STRING)
    @Column(name = "situacao", nullable = false, length = 15)
    private SituacaoOrdem situacao = SituacaoOrdem.PLANEJADA;

    @Enumerated(EnumType.STRING)
    @Column(name = "origem", nullable = false, length = 20)
    private OrigemOrdem origem = OrigemOrdem.MANUAL;

    @Column(name = "origem_id")
    private Long origemId;

    @Column(name = "data_prevista")
    private LocalDate dataPrevista;

    @Column(name = "observacao", length = 1000)
    private String observacao;

    /** Mudança de situação em andamento (chamada ao estoque fora da transação); vencida, pode ser retomada. */
    @Column(name = "transicao_iniciada_em")
    private java.time.Instant transicaoIniciadaEm;

    public boolean transicaoEmAndamento() {
        return transicaoIniciadaEm != null
                && transicaoIniciadaEm.isAfter(java.time.Instant.now().minus(java.time.Duration.ofMinutes(15)));
    }

    @OneToMany(mappedBy = "ordem", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<OrdemProducaoMaterial> materiais = new ArrayList<>();

    public void adicionarMaterial(Long produtoId, BigDecimal quantidade) {
        OrdemProducaoMaterial material = new OrdemProducaoMaterial();
        material.setOrdem(this);
        material.setProdutoId(produtoId);
        material.setQuantidadePrevista(quantidade);
        materiais.add(material);
    }

    @OneToMany(mappedBy = "ordem", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<OrdemProducaoOperacao> operacoes = new ArrayList<>();

    public void adicionarOperacao(CentroTrabalho centro, String descricao, BigDecimal minutos) {
        OrdemProducaoOperacao operacao = new OrdemProducaoOperacao();
        operacao.setOrdem(this);
        operacao.setCentro(centro);
        operacao.setDescricao(descricao);
        operacao.setMinutosPrevistos(minutos);
        operacao.setCustoHora(centro.getCustoHora());
        operacao.setCustoMaquinaHora(centro.getCustoMaquinaHora());
        operacao.setCustoIndiretoHora(centro.getCustoIndiretoHora());
        operacoes.add(operacao);
    }
}
