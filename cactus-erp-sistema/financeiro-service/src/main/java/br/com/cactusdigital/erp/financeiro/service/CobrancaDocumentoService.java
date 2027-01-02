package br.com.cactusdigital.erp.financeiro.service;

import br.com.cactusdigital.erp.common.email.SmtpCliente;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.common.report.ReportEngine;
import br.com.cactusdigital.erp.common.report.ReportFormat;
import br.com.cactusdigital.erp.financeiro.dto.BaixaResponse;
import br.com.cactusdigital.erp.financeiro.dto.CobrancaDtos.RegistroRequest;
import br.com.cactusdigital.erp.financeiro.dto.CobrancaDtos.RegistroResponse;
import br.com.cactusdigital.erp.financeiro.dto.ContaReceberResponse;
import br.com.cactusdigital.erp.financeiro.dto.TipoTituloRelatorio;
import br.com.cactusdigital.erp.financeiro.entity.CanalCobranca;
import br.com.cactusdigital.erp.financeiro.entity.SituacaoTitulo;
import br.com.cactusdigital.erp.financeiro.exception.FinanceiroErrorCode;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Documentos ao cliente: recibo de pagamento em PDF e cobrança por e-mail. */
@Service
public class CobrancaDocumentoService {

    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final ContaReceberService tituloService;
    private final CobrancaService cobrancaService;
    private final RelatorioFinanceiroNomesService nomesService;
    private final ReportEngine reportEngine;
    private final SmtpCliente smtp;

    public CobrancaDocumentoService(ContaReceberService tituloService, CobrancaService cobrancaService,
            RelatorioFinanceiroNomesService nomesService, ReportEngine reportEngine,
            @Value("${cactus.financeiro.email.smtp.host:}") String host,
            @Value("${cactus.financeiro.email.smtp.port:587}") int porta,
            @Value("${cactus.financeiro.email.smtp.security:STARTTLS}") String seguranca,
            @Value("${cactus.financeiro.email.smtp.user:}") String usuario,
            @Value("${cactus.financeiro.email.smtp.password:}") String senha,
            @Value("${cactus.financeiro.email.from:}") String remetente) {
        this.tituloService = tituloService;
        this.cobrancaService = cobrancaService;
        this.nomesService = nomesService;
        this.reportEngine = reportEngine;
        this.smtp = host.isBlank() ? null : new SmtpCliente(host, porta, seguranca, usuario, senha, remetente, "Financeiro");
        if (smtp != null) {
            smtp.validar();
        }
    }

    public byte[] recibo(Long contaId, Long baixaId) {
        ContaReceberResponse titulo = tituloService.buscarPorId(contaId);
        BaixaResponse baixa = titulo.baixas().stream().filter(b -> b.id().equals(baixaId)).findFirst()
                .orElseThrow(() -> NotFoundException.of("Baixa de conta a receber", baixaId));
        if (baixa.estornado()) {
            throw new ConflictException(FinanceiroErrorCode.BAIXA_JA_ESTORNADA, "Baixa estornada não gera recibo");
        }
        Map<String, Object> p = new HashMap<>();
        p.put("P_TITULO", "Recibo de pagamento nº " + baixa.id());
        p.put("P_CORPO", textoRecibo(titulo, baixa, nomesService.nomePessoa(TipoTituloRelatorio.RECEBER, titulo.clienteId())));
        p.put("P_DATA_GERACAO", LocalDate.now().format(DATA));
        return reportEngine.gerar(getClass().getClassLoader(), "reports/recibo.jrxml", List.of(), p, ReportFormat.PDF);
    }

    static String textoRecibo(ContaReceberResponse titulo, BaixaResponse baixa, String cliente) {
        StringBuilder b = new StringBuilder("Recebemos de ").append(cliente).append(" a quantia de ")
                .append(moeda(baixa.valorBaixa())).append(", em ").append(baixa.dataBaixa().format(DATA))
                .append(", referente a ").append(referencia(titulo)).append('.');
        if (baixa.valorDesconto() != null && baixa.valorDesconto().signum() > 0) {
            b.append("\n\nDesconto concedido: ").append(moeda(baixa.valorDesconto()));
        }
        b.append("\n\nValor do título: ").append(moeda(titulo.valorOriginal()))
                .append("\nSaldo em aberto nesta data de emissão: ").append(moeda(titulo.valorSaldo()));
        return b.toString();
    }

    /** Envia e registra o contato na régua de cobrança. */
    public RegistroResponse enviarCobranca(Long contaId, String destinatario, String mensagem) {
        ContaReceberResponse titulo = tituloService.buscarPorId(contaId);
        if (titulo.situacao() != SituacaoTitulo.ABERTA && titulo.situacao() != SituacaoTitulo.PARCIAL) {
            throw new ConflictException(FinanceiroErrorCode.TITULO_SEM_SALDO_PARA_COBRAR);
        }
        if (smtp == null) {
            throw new BusinessException(FinanceiroErrorCode.EMAIL_NAO_CONFIGURADO);
        }
        String para = destinatario.trim();
        try {
            smtp.enviar(para, "Cobrança: " + referencia(titulo), textoCobranca(titulo, mensagem), null,
                    nomesService.nomeEmpresa(titulo.empresaId()), null);
        } catch (RuntimeException e) {
            throw new BusinessException(FinanceiroErrorCode.EMAIL_FALHOU, "Não foi possível enviar o e-mail: " + e.getMessage());
        }
        return cobrancaService.registrar(contaId,
                new RegistroRequest(CanalCobranca.EMAIL, "Cobrança enviada por e-mail para " + para, null));
    }

    static String textoCobranca(ContaReceberResponse titulo, String mensagem) {
        StringBuilder b = new StringBuilder();
        if (mensagem != null && !mensagem.isBlank()) {
            b.append(mensagem.trim()).append("\n\n");
        }
        b.append("Título: ").append(referencia(titulo))
                .append("\nVencimento: ").append(titulo.dataVencimento().format(DATA))
                .append(titulo.vencido() ? " (vencido há " + titulo.diasAtraso() + " dia(s))" : "")
                .append("\nValor em aberto: ").append(moeda(titulo.valorAtualizado()));
        return b.toString();
    }

    private static String referencia(ContaReceberResponse t) {
        String doc = t.numeroDocumento();
        return doc != null && !doc.isBlank() ? doc : "título #" + t.id();
    }

    private static String moeda(BigDecimal v) {
        return NumberFormat.getCurrencyInstance(Locale.of("pt", "BR")).format(v == null ? BigDecimal.ZERO : v).replace('\u00a0', ' ');
    }
}
