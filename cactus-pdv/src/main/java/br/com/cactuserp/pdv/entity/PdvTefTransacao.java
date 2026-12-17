package br.com.cactuserp.pdv.entity;

import lombok.Getter;
import lombok.Setter;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Transação TEF (cartão crédito/débito/PIX) com máquina de estados persistida ({@link StatusTef}).
 * Mapeia {@code PDV_TEF_TRANSACAO}. A linha nasce ANTES de o TEF ser chamado e cada mudança de estado é
 * commitada na hora — é isso que permite resolver pendências após queda de energia/crash.
 */
@Entity
@Table(name = "PDV_TEF_TRANSACAO")
@Getter
@Setter
public class PdvTefTransacao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID")
    private Long id;

    @Column(name = "REFERENCIA", nullable = false, length = 40, unique = true)
    private String referencia;

    @Column(name = "ID_PDV_VENDA_CABECALHO", nullable = false)
    private Long idPdvVendaCabecalho;

    @Column(name = "SEQUENCIA", nullable = false)
    private Integer sequencia;

    @Column(name = "TENTATIVA", nullable = false)
    private Integer tentativa = 1;

    @Column(name = "ID_PDV_CAIXA")
    private Long idPdvCaixa;

    @Column(name = "ID_PDV_OPERADOR")
    private Long idPdvOperador;

    @Convert(converter = TipoTransacaoTefConverter.class)
    @Column(name = "TIPO", nullable = false, length = 1, columnDefinition = "CHAR(1)")
    private TipoTransacaoTef tipo;

    @Column(name = "VALOR", nullable = false, precision = 18, scale = 2)
    private BigDecimal valor;

    @Column(name = "PARCELAS", nullable = false)
    private Integer parcelas = 1;

    @Convert(converter = StatusTefConverter.class)
    @Column(name = "SITUACAO", nullable = false, length = 1, columnDefinition = "CHAR(1)")
    private StatusTef situacao = StatusTef.INICIADA;

    @Column(name = "NSU", length = 30)
    private String nsu;
    @Column(name = "NSU_HOST", length = 30)
    private String nsuHost;
    @Column(name = "AUTORIZACAO", length = 20)
    private String autorizacao;
    @Column(name = "BANDEIRA", length = 30)
    private String bandeira;
    @Column(name = "REDE", length = 30)
    private String rede;
    @Column(name = "CODIGO_RETORNO", length = 10)
    private String codigoRetorno;
    @Column(name = "MENSAGEM", length = 250)
    private String mensagem;
    @Column(name = "COMPROVANTE_LOJA", columnDefinition = "TEXT")
    private String comprovanteLoja;
    @Column(name = "COMPROVANTE_CLIENTE", columnDefinition = "TEXT")
    private String comprovanteCliente;
    @Column(name = "NSU_CANCELAMENTO", length = 30)
    private String nsuCancelamento;
    @Column(name = "COMPROVANTE_CANCELAMENTO", columnDefinition = "TEXT")
    private String comprovanteCancelamento;
    @Column(name = "MOTIVO_CANCELAMENTO", length = 255)
    private String motivoCancelamento;
    @Column(name = "ID_GERENTE_CANCELAMENTO")
    private Long idGerenteCancelamento;
    @Column(name = "TENTATIVAS_RESOLUCAO", nullable = false)
    private Integer tentativasResolucao = 0;

    @Column(name = "DATA_CRIACAO", nullable = false)
    private LocalDateTime dataCriacao;
    @Column(name = "DATA_ATUALIZACAO", nullable = false)
    private LocalDateTime dataAtualizacao;

    public PdvTefTransacao() {}

    /** Transição validada pela máquina de estados; qualquer salto inválido é bug e falha alto. */
    public void transitar(StatusTef novo) {
        if (!situacao.podeIrPara(novo)) {
            throw new IllegalStateException("Transição TEF inválida: " + situacao + " -> " + novo
                    + " (transação " + referencia + ")");
        }
        this.situacao = novo;
        this.dataAtualizacao = LocalDateTime.now();
    }

    public void tocar() {
        this.dataAtualizacao = LocalDateTime.now();
    }

    public void setReferencia(String v) { this.referencia = v; }
    public void setIdPdvVendaCabecalho(Long v) { this.idPdvVendaCabecalho = v; }
    public void setSequencia(Integer v) { this.sequencia = v; }
    public void setTentativa(Integer v) { this.tentativa = v; }
    public void setIdPdvCaixa(Long v) { this.idPdvCaixa = v; }
    public void setIdPdvOperador(Long v) { this.idPdvOperador = v; }
    public void setTipo(TipoTransacaoTef v) { this.tipo = v; }
    public void setValor(BigDecimal v) { this.valor = v; }
    public void setParcelas(Integer v) { this.parcelas = v; }
    public void setNsu(String v) { this.nsu = v; }
    public void setNsuHost(String v) { this.nsuHost = v; }
    public void setAutorizacao(String v) { this.autorizacao = v; }
    public void setBandeira(String v) { this.bandeira = v; }
    public void setRede(String v) { this.rede = v; }
    public void setCodigoRetorno(String v) { this.codigoRetorno = v; }
    public void setMensagem(String v) {
        this.mensagem = v == null ? null : (v.length() > 250 ? v.substring(0, 250) : v);
    }
    public void setComprovanteLoja(String v) { this.comprovanteLoja = v; }
    public void setComprovanteCliente(String v) { this.comprovanteCliente = v; }
    public void setNsuCancelamento(String v) { this.nsuCancelamento = v; }
    public void setComprovanteCancelamento(String v) { this.comprovanteCancelamento = v; }
    public void setMotivoCancelamento(String v) { this.motivoCancelamento = v; }
    public void setIdGerenteCancelamento(Long v) { this.idGerenteCancelamento = v; }
    public void setTentativasResolucao(Integer v) { this.tentativasResolucao = v; }
    public void setDataCriacao(LocalDateTime v) { this.dataCriacao = v; }
    public void setDataAtualizacao(LocalDateTime v) { this.dataAtualizacao = v; }
}
