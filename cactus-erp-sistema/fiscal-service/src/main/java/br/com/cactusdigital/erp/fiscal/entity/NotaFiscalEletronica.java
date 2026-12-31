package br.com.cactusdigital.erp.fiscal.entity;

import br.com.cactusdigital.erp.common.domain.FiltroEmpresa;
import org.hibernate.annotations.Filter;
import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/**
 * NF-e (modelo 55) composta a partir de uma {@code VendaCabecalho} (vendas-service, Fase
 * 7) — validado contra {@code fenix.sql.NFE_CABECALHO}/{@code NFE_DETALHE} (82/38 colunas
 * na fonte; esta é uma modelagem pragmática cobrindo o essencial pra uma venda de
 * mercadoria comum: emitente/destinatário/itens/impostos/total, sem os cenários satélite
 * do fenix — importação, cana-de-açúcar, veículo, medicamento, armamento, combustível —
 * que ficam fora de escopo, registrados no CLAUDE.md).
 * <p>
 * {@code vendaId}/{@code empresaId}/{@code clienteId}/{@code transportadoraId} são
 * referências SOLTAS pro {@code vendas-service}/{@code cadastro-base-service} — resolvidas
 * uma única vez em {@code NotaFiscalEletronicaService#gerarDeVenda}, não a cada leitura.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Filter(name = FiltroEmpresa.NOME)
@Entity
@Table(name = "nota_fiscal_eletronica")
public class NotaFiscalEletronica extends BaseEntity implements Transmissivel {

    @Column(name = "transmissao_token", columnDefinition = "char(36)", length = 36)
    private String transmissaoToken;

    @Column(name = "transmissao_em")
    private Instant transmissaoEm;

    @Column(name = "venda_id")
    private Long vendaId;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "cliente_id")
    private Long clienteId;

    @Column(name = "transportadora_id")
    private Long transportadoraId;

    /** Preenchido só na NF-e de devolução ({@code finNFe=4}), ver {@code DevolucaoNfeService}. */
    @Column(name = "nota_origem_id")
    private Long notaOrigemId;

    @Column(name = "chave_referenciada", length = 44)
    private String chaveReferenciada;

    /** NF-e de pedido da loja virtual (sem venda/cliente do ERP), ver {@code NotaFiscalPedidoService}. */
    @Column(name = "pedido_id")
    private Long pedidoId;

    @Column(name = "codigo_ibge_destino")
    private Integer codigoIbgeDestino;

    @Builder.Default
    @Column(name = "modelo", nullable = false, length = 2)
    private String modelo = "55";

    @Column(name = "serie", length = 3)
    private String serie;

    @Column(name = "numero")
    private Long numero;

    @Column(name = "chave_acesso", length = 44)
    private String chaveAcesso;

    @Column(name = "protocolo_autorizacao", length = 30)
    private String protocoloAutorizacao;

    @Column(name = "protocolo_cancelamento", length = 20)
    private String protocoloCancelamento;

    @Column(name = "data_cancelamento")
    private Instant dataCancelamento;

    @Column(name = "justificativa_cancelamento", length = 255)
    private String justificativaCancelamento;

    @Column(name = "data_emissao")
    private Instant dataEmissao;

    @Column(name = "data_saida")
    private Instant dataSaida;

    @Column(name = "volumes_quantidade")
    private Integer volumesQuantidade;

    @Column(name = "volumes_especie", length = 60)
    private String volumesEspecie;

    @Column(name = "peso_liquido", precision = 15, scale = 3)
    private BigDecimal pesoLiquido;

    @Column(name = "peso_bruto", precision = 15, scale = 3)
    private BigDecimal pesoBruto;

    @Enumerated(EnumType.STRING)
    @Column(name = "ambiente", length = 15)
    private AmbienteFiscal ambiente;

    @Builder.Default
    @Column(name = "valor_total", nullable = false, precision = 18, scale = 6)
    private BigDecimal valorTotal = BigDecimal.ZERO;

    /** Totais de IBS/CBS (grupo W03 IBSCBSTot) — soma dos itens, preenchidos só para emitente CRT 3. */
    @Column(name = "valor_base_ibs_cbs", precision = 15, scale = 2)
    private BigDecimal valorBaseIbsCbs;

    @Column(name = "valor_ibs_uf", precision = 15, scale = 2)
    private BigDecimal valorIbsUf;

    @Column(name = "valor_ibs_municipio", precision = 15, scale = 2)
    private BigDecimal valorIbsMunicipio;

    @Column(name = "valor_ibs", precision = 15, scale = 2)
    private BigDecimal valorIbs;

    @Column(name = "valor_cbs", precision = 15, scale = 2)
    private BigDecimal valorCbs;

    @Column(name = "valor_diferimento_ibs_uf", precision = 15, scale = 2)
    private BigDecimal valorDiferimentoIbsUf;

    @Column(name = "valor_diferimento_ibs_municipio", precision = 15, scale = 2)
    private BigDecimal valorDiferimentoIbsMunicipio;

    @Column(name = "valor_diferimento_cbs", precision = 15, scale = 2)
    private BigDecimal valorDiferimentoCbs;

    @Enumerated(EnumType.STRING)
    @Column(name = "situacao", nullable = false, length = 15)
    private SituacaoNotaFiscal situacao;

    @Column(name = "mensagem_sefaz", length = 500)
    private String mensagemSefaz;

    /** Aviso não bloqueante da SEFAZ (ex.: cancelamento homologado fora do prazo, cStat 155). */
    @Column(name = "aviso_sefaz", length = 500)
    private String avisoSefaz;

    /** cStat do último retorno da SEFAZ (100 = autorizada; 2xx/5xx/7xx = rejeição; 110/301/302/303 = denegada). */
    @Column(name = "codigo_status_sefaz", length = 3)
    private String codigoStatusSefaz;

    /** Estoque/financeiro já refletem esta nota (devolução ou ICMS-ST); nulo = pendente, reprocessável. */
    @Column(name = "integrado_em")
    private Instant integradoEm;

    @Column(name = "integracao_erro", length = 500)
    private String integracaoErro;

    @Builder.Default
    @OneToMany(mappedBy = "notaFiscal", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    private List<NotaFiscalEletronicaItem> itens = new ArrayList<>();

    /** Parcelas da venda a prazo, preenchidas só durante a transmissão (ver {@code FaturaNfeService}). */
    @Builder.Default
    @Transient
    private List<DuplicataNfe> duplicatas = new ArrayList<>();
}
