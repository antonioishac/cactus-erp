package br.com.cactusdigital.erp.producao.entity;

import br.com.cactusdigital.erp.common.domain.FiltroEmpresa;
import org.hibernate.annotations.Filter;
import br.com.cactusdigital.erp.common.domain.BaseEntity;
import br.com.cactusdigital.erp.common.domain.Situacao;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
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
@Table(name = "ficha_tecnica")
public class FichaTecnica extends BaseEntity {

    @Column(name = "empresa_id", nullable = false, updatable = false)
    private Long empresaId;

    @Column(name = "produto_id", nullable = false, updatable = false)
    private Long produtoId;

    @Column(name = "versao", nullable = false, updatable = false)
    private int versao;

    @Column(name = "descricao", nullable = false, length = 150)
    private String descricao;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo", nullable = false, length = 20)
    private TipoFicha tipo;

    /** Quantidade produzida por uma execução da ficha, na unidade de estoque do produto. */
    @Column(name = "rendimento", nullable = false, precision = 18, scale = 6)
    private BigDecimal rendimento;

    @Column(name = "unidade", nullable = false, length = 10)
    private String unidade;

    @Column(name = "vigencia_inicio", nullable = false)
    private LocalDate vigenciaInicio;

    @Column(name = "vigencia_fim")
    private LocalDate vigenciaFim;

    @Column(name = "observacao", length = 1000)
    private String observacao;

    @Column(name = "situacao", nullable = false, length = 1)
    private Situacao situacao = Situacao.ATIVO;

    @OneToMany(mappedBy = "ficha", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sequencia")
    private List<FichaTecnicaItem> itens = new ArrayList<>();

    public void adicionarItem(FichaTecnicaItem item) {
        item.setFicha(this);
        item.setSequencia(itens.size() + 1);
        itens.add(item);
    }

    public boolean vigenteEm(LocalDate data) {
        return !data.isBefore(vigenciaInicio) && (vigenciaFim == null || !data.isAfter(vigenciaFim));
    }

    @OneToMany(mappedBy = "ficha", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sequencia")
    private List<FichaOperacao> operacoes = new ArrayList<>();

    public void adicionarOperacao(FichaOperacao operacao) {
        operacao.setFicha(this);
        operacao.setSequencia(operacoes.size() + 1);
        operacoes.add(operacao);
    }
}
