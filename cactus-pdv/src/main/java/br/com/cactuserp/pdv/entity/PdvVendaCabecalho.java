package br.com.cactuserp.pdv.entity;

import lombok.Getter;
import lombok.Setter;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Cabeçalho de uma venda (cupom) no PDV.
 *
 * <p>Mapeia a tabela {@code PDV_VENDA_CABECALHO}. Um cupom nasce com status
 * {@link StatusVenda#A} ao primeiro bip de produto, recebe N itens
 * ({@link PdvVendaDetalhe}) e termina com {@link StatusVenda#F} (finalizada)
 * ou {@link StatusVenda#C} (cancelada).
 *
 * <p>Esta entidade é o agregado central da operação fiscal — toda venda
 * passa por aqui, e o {@code HASH_REGISTRO} torna o registro auditável
 * para o fisco (PAF-NFC-e).
 */
@Entity
@Table(name = "PDV_VENDA_CABECALHO")
@Getter
@Setter
public class PdvVendaCabecalho {

    // ====== Identificação ====================================================
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID")
    private Long id;

    // ====== Relacionamentos ==================================================
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ID_CLIENTE")
    private Cliente cliente;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ID_COLABORADOR")
    private Colaborador colaborador;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ID_PDV_MOVIMENTO")
    private PdvMovimento pdvMovimento;

    @OneToMany(mappedBy = "pdvVendaCabecalho",
            cascade = CascadeType.ALL,
            orphanRemoval = false,
            fetch = FetchType.LAZY)
    private List<PdvVendaDetalhe> detalhes = new ArrayList<>();

    // ====== Identificação fiscal =============================================
    @Column(name = "CFOP")
    private Integer cfop;

    @Column(name = "COO")
    private Integer coo;

    @Column(name = "CCF")
    private Integer ccf;

    // ====== Data e hora da venda =============================================
    @Column(name = "DATA_VENDA")
    private LocalDate dataVenda;

    @Column(name = "HORA_VENDA", length = 8)
    private String horaVenda;

    // ====== Valores principais ===============================================
    @Column(name = "VALOR_VENDA", precision = 18, scale = 6)
    private BigDecimal valorVenda;

    @Column(name = "TAXA_DESCONTO", precision = 18, scale = 6)
    private BigDecimal taxaDesconto;

    @Column(name = "VALOR_DESCONTO", precision = 18, scale = 6)
    private BigDecimal valorDesconto;

    @Column(name = "TAXA_ACRESCIMO", precision = 18, scale = 6)
    private BigDecimal taxaAcrescimo;

    @Column(name = "VALOR_ACRESCIMO", precision = 18, scale = 6)
    private BigDecimal valorAcrescimo;

    @Column(name = "VALOR_FINAL", precision = 18, scale = 6)
    private BigDecimal valorFinal;

    @Column(name = "VALOR_RECEBIDO", precision = 18, scale = 6)
    private BigDecimal valorRecebido;

    @Column(name = "VALOR_TROCO", precision = 18, scale = 6)
    private BigDecimal valorTroco;

    @Column(name = "VALOR_CANCELADO", precision = 18, scale = 6)
    private BigDecimal valorCancelado;

    @Column(name = "VALOR_TOTAL_PRODUTOS", precision = 18, scale = 6)
    private BigDecimal valorTotalProdutos;

    @Column(name = "VALOR_TOTAL_DOCUMENTO", precision = 18, scale = 6)
    private BigDecimal valorTotalDocumento;

    // ====== Bases e valores tributários ======================================
    @Column(name = "VALOR_BASE_ICMS", precision = 18, scale = 6)
    private BigDecimal valorBaseIcms;

    @Column(name = "VALOR_ICMS", precision = 18, scale = 6)
    private BigDecimal valorIcms;

    @Column(name = "VALOR_ICMS_OUTRAS", precision = 18, scale = 6)
    private BigDecimal valorIcmsOutras;

    @Column(name = "VALOR_ISSQN", precision = 18, scale = 6)
    private BigDecimal valorIssqn;

    @Column(name = "VALOR_PIS", precision = 18, scale = 6)
    private BigDecimal valorPis;

    @Column(name = "VALOR_COFINS", precision = 18, scale = 6)
    private BigDecimal valorCofins;

    @Column(name = "VALOR_ACRESCIMO_ITENS", precision = 18, scale = 6)
    private BigDecimal valorAcrescimoItens;

    @Column(name = "VALOR_DESCONTO_ITENS", precision = 18, scale = 6)
    private BigDecimal valorDescontoItens;

    // ====== Status e flags ===================================================
    @Enumerated(EnumType.STRING)
    @Column(name = "STATUS_VENDA", length = 1, columnDefinition = "CHAR(1)")
    private StatusVenda statusVenda;

    @Enumerated(EnumType.STRING)
    @Column(name = "CUPOM_CANCELADO", length = 1, columnDefinition = "CHAR(1)")
    private SimNao cupomCancelado;

    // ====== Dados do cliente desnormalizados (para o cupom impresso) ========
    @Column(name = "NOME_CLIENTE", length = 100)
    private String nomeCliente;

    @Column(name = "CPF_CNPJ_CLIENTE", length = 14)
    private String cpfCnpjCliente;

    // ====== Auditoria fiscal (PAF-NFC-e) ====================================
    /** Hash de integridade calculado pelo VendaService antes de persistir. */
    @Column(name = "HASH_REGISTRO", length = 64)
    private String hashRegistro;

    @Column(name = "TIPO_OPERACAO", length = 3, columnDefinition = "CHAR(3)")
    private String tipoOperacao; // NFC (NFC-e) | REC (recibo). SAT/MFE extintos em 01/01/2026.

    // === Fiscal — NFC-e direto na SEFAZ (ver EmissaoFiscalService) ===
    // NULL = venda anterior a essa feature, ainda não processada.

    /**
     * N=Não habilitada (recibo) | E=Autorizada | O=Contingência offline aguardando transmissão | R=Rejeitada (requer
     * correção) | D=Denegada | P=Pendente (falha antes de assinar) | C=Venda cancelada antes da emissão.
     * Constantes em {@link StatusFiscal}.
     */
    @Column(name = "STATUS_FISCAL", length = 1, columnDefinition = "CHAR(1)")
    private String statusFiscal;

    @Column(name = "CHAVE_ACESSO_FISCAL", length = 44)
    private String chaveAcessoFiscal;

    @Column(name = "PROTOCOLO_AUTORIZACAO", length = 30)
    private String protocoloAutorizacao;

    @Column(name = "MENSAGEM_FISCAL", length = 500)
    private String mensagemFiscal;

    @Column(name = "NFCE_SERIE")
    private Integer nfceSerie;

    @Column(name = "NFCE_NUMERO")
    private Long nfceNumero;

    /** 1 = normal, 9 = contingência offline. */
    @Column(name = "NFCE_TIPO_EMISSAO", length = 1, columnDefinition = "CHAR(1)")
    private String nfceTipoEmissao;

    /** dhEmi da NFC-e (horário de Brasília). Mantido entre tentativas para o documento sair idêntico. */
    @Column(name = "NFCE_DATA_HORA_EMISSAO")
    private LocalDateTime nfceDataHoraEmissao;

    @Column(name = "CODIGO_STATUS_SEFAZ", length = 3)
    private String codigoStatusSefaz;

    @Column(name = "ID_GERADO_DISPOSITIVO")
    private Integer idGeradoDispositivo;

    @Column(name = "ID_DISPOSITIVO", length = 100)
    private String idDispositivo;

    // ====== Rastreabilidade — origem da venda (Fase 1.2) ===================
    /**
     * De onde veio essa venda: Balcão, Mesa, Comanda, Delivery ou Externa.
     * Default B (balcão) — todas as vendas existentes ficam como Balcão.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "ORIGEM_VENDA", length = 1, columnDefinition = "CHAR(1)", nullable = false)
    private OrigemVenda origemVenda = OrigemVenda.B;

    /**
     * Vínculo com a conta aberta (mesa/comanda/delivery) de origem.
     * NULL quando origem = B (balcão direto).
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ID_CONTA_ABERTA")
    private ContaAberta contaAberta;

    /**
     * ID do garçom responsável pela venda. Reservado pra quando criarmos
     * tabela GARCOM no próximo módulo (app mobile). Hoje fica null.
     */
    @Column(name = "ID_GARCOM")
    private Integer idGarcom;

    // ====== Cancelamento de venda já FECHADA (CancelamentoVendaService) ========
    // Nulos para cupom aberto que foi abortado (cancelarCupom) — ali não há
    // documento fiscal nem autorização a registrar.
    @Column(name = "DATA_CANCELAMENTO")
    private LocalDate dataCancelamento;

    @Column(name = "HORA_CANCELAMENTO", length = 8)
    private String horaCancelamento;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ID_OPERADOR_CANCELAMENTO")
    private PdvOperador operadorCancelamento;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ID_GERENTE_CANCELAMENTO")
    private PdvOperador gerenteCancelamento;

    @Column(name = "JUSTIFICATIVA_CANCELAMENTO", length = 255)
    private String justificativaCancelamento;

    @Column(name = "PROTOCOLO_CANCELAMENTO", length = 30)
    private String protocoloCancelamento;

    // ====== Construtores =====================================================
    public PdvVendaCabecalho() {}

    // ====== Helpers de negócio ==============================================
    /** Adiciona um detalhe e configura o relacionamento inverso. */
    public void adicionarDetalhe(PdvVendaDetalhe detalhe) {
        detalhes.add(detalhe);
        detalhe.setPdvVendaCabecalho(this);
    }

    /** Preenchido enquanto a venda está em espera (pausada para atender o próximo). */
    @Column(name = "EM_ESPERA_DESDE")
    private java.time.LocalDateTime emEsperaDesde;

    @Column(name = "IDENTIFICACAO_ESPERA", length = 60)
    private String identificacaoEspera;

    public java.time.LocalDateTime getEmEsperaDesde() { return emEsperaDesde; }

    public void setEmEsperaDesde(java.time.LocalDateTime v) { this.emEsperaDesde = v; }

    public String getIdentificacaoEspera() { return identificacaoEspera; }

    public void setIdentificacaoEspera(String v) { this.identificacaoEspera = v; }

    /** Orçamento do ERP reservado por este cupom; volta a nulo quando a reserva é devolvida. */
    @lombok.Setter
    @Column(name = "ID_ORCAMENTO_ERP")
    private Long idOrcamentoErp;

    @lombok.Setter
    @Column(name = "ID_VENDEDOR_ERP")
    private Long idVendedorErp;

    @lombok.Setter
    @Column(name = "NOME_VENDEDOR", length = 100)
    private String nomeVendedor;

    /** Atalho — true quando o cupom ainda pode receber itens. */
    public boolean estaAberto() {
        return statusVenda == StatusVenda.A;
    }

    // ====== Getters / Setters ===============================================

    public void setValorVenda(BigDecimal v) { this.valorVenda = v; }

    public void setTaxaDesconto(BigDecimal v) { this.taxaDesconto = v; }

    public void setValorDesconto(BigDecimal v) { this.valorDesconto = v; }

    public void setTaxaAcrescimo(BigDecimal v) { this.taxaAcrescimo = v; }

    public void setValorAcrescimo(BigDecimal v) { this.valorAcrescimo = v; }

    public void setValorFinal(BigDecimal v) { this.valorFinal = v; }

    public void setValorRecebido(BigDecimal v) { this.valorRecebido = v; }

    public void setValorTroco(BigDecimal v) { this.valorTroco = v; }

    public void setValorCancelado(BigDecimal v) { this.valorCancelado = v; }

    public void setValorTotalProdutos(BigDecimal v) { this.valorTotalProdutos = v; }

    public void setValorTotalDocumento(BigDecimal v) { this.valorTotalDocumento = v; }

    public void setValorBaseIcms(BigDecimal v) { this.valorBaseIcms = v; }

    public void setValorIcms(BigDecimal v) { this.valorIcms = v; }

    public void setValorIcmsOutras(BigDecimal v) { this.valorIcmsOutras = v; }

    public void setValorIssqn(BigDecimal v) { this.valorIssqn = v; }

    public void setValorPis(BigDecimal v) { this.valorPis = v; }

    public void setValorCofins(BigDecimal v) { this.valorCofins = v; }

    public void setValorAcrescimoItens(BigDecimal v) { this.valorAcrescimoItens = v; }

    public void setValorDescontoItens(BigDecimal v) { this.valorDescontoItens = v; }

    public void setOrigemVenda(OrigemVenda v) { this.origemVenda = v; }

    public void setContaAberta(ContaAberta c) { this.contaAberta = c; }
}
