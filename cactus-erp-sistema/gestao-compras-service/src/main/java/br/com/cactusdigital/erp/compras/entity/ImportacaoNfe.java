package br.com.cactusdigital.erp.compras.entity;

import br.com.cactusdigital.erp.common.domain.FiltroEmpresa;
import org.hibernate.annotations.Filter;
import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import lombok.*;
import lombok.experimental.SuperBuilder;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Filter(name = FiltroEmpresa.NOME)
@Entity
@Table(name = "importacao_nfe")
public class ImportacaoNfe extends BaseEntity {

    private Long empresaId;
    @Column(columnDefinition = "char(44)")
    private String chaveAcesso;
    private String numero;
    private String serie;
    @Column(columnDefinition = "char(1)")
    private String ambiente;
    private LocalDate dataEmissao;
    private String emitCnpj;
    private String emitNome;
    private String emitFantasia;
    private String emitIe;
    private String emitLogradouro;
    private String emitNumero;
    private String emitBairro;
    private String emitMunicipio;
    private String emitCodigoIbge;
    private String emitUf;
    private String emitCep;
    private String emitFone;
    private BigDecimal valorProdutos;
    private BigDecimal valorTotal;
    @Enumerated(EnumType.STRING)
    private OrigemImportacaoNfe origem;
    private Long dfeDocumentoId;
    @Enumerated(EnumType.STRING)
    private SituacaoImportacaoNfe situacao;
    private Long fornecedorId;
    private Long pedidoId;
    private Long recebimentoId;
    private int tentativa;
    private Long usuarioId;
    private Instant dataConfirmacao;
    /** Confirmação ou estorno em andamento (chamadas remotas fora da transação). */
    private Instant processandoDesde;
    @Column(columnDefinition = "mediumtext")
    private String xml;

    @Builder.Default
    @OneToMany(mappedBy = "importacao", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("numeroItem")
    private List<ImportacaoNfeItem> itens = new ArrayList<>();

    @Builder.Default
    @OneToMany(mappedBy = "importacao", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("dataVencimento")
    private List<ImportacaoNfeDuplicata> duplicatas = new ArrayList<>();
}
