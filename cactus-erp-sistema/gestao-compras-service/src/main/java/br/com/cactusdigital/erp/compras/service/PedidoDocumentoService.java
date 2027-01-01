package br.com.cactusdigital.erp.compras.service;

import br.com.cactusdigital.erp.common.email.SmtpCliente;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.common.report.NomeLookup;
import br.com.cactusdigital.erp.common.report.NomeLookupRestClient;
import br.com.cactusdigital.erp.common.report.NomeResolver;
import br.com.cactusdigital.erp.common.report.ReportEngine;
import br.com.cactusdigital.erp.common.report.ReportFormat;
import br.com.cactusdigital.erp.compras.client.CadastroClient;
import br.com.cactusdigital.erp.compras.dto.PedidoCompraItemResponse;
import br.com.cactusdigital.erp.compras.dto.PedidoCompraResponse;
import br.com.cactusdigital.erp.compras.entity.SituacaoPedidoCompra;
import br.com.cactusdigital.erp.compras.exception.ComprasErrorCode;
import br.com.cactusdigital.erp.compras.repository.PedidoCompraRepository;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;

/** PDF do pedido e envio por e-mail ao fornecedor (o corpo leva os itens; o PDF é baixado pela tela). */
@Service
public class PedidoDocumentoService {

    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final Locale PT_BR = Locale.of("pt", "BR");

    public record Linha(Integer sequencia, String produto, BigDecimal quantidade, BigDecimal valorUnitario,
            BigDecimal valorDesconto, BigDecimal valorTotal) {
    }

    record Documento(PedidoCompraResponse pedido, String fornecedor, List<Linha> linhas) {
    }

    private final PedidoCompraService pedidoService;
    private final CadastroClient cadastroClient;
    private final ReportEngine reportEngine;
    private final NomeLookup produtos;
    private final NomeLookup fornecedores;
    private final PlatformTransactionManager transactionManager;
    private final PedidoCompraRepository repository;
    private final SmtpCliente smtp;

    public PedidoDocumentoService(PedidoCompraService pedidoService, CadastroClient cadastroClient,
            ReportEngine reportEngine, RestClient cadastroBaseRestClient, PlatformTransactionManager transactionManager,
            PedidoCompraRepository repository,
            @Value("${cactus.compras.email.smtp.host:}") String host,
            @Value("${cactus.compras.email.smtp.port:587}") int porta,
            @Value("${cactus.compras.email.smtp.security:STARTTLS}") String seguranca,
            @Value("${cactus.compras.email.smtp.user:}") String usuario,
            @Value("${cactus.compras.email.smtp.password:}") String senha,
            @Value("${cactus.compras.email.from:}") String remetente) {
        this.pedidoService = pedidoService;
        this.cadastroClient = cadastroClient;
        this.reportEngine = reportEngine;
        this.produtos = new NomeLookupRestClient(cadastroBaseRestClient, "/api/v1/produtos/nomes");
        this.fornecedores = new NomeLookupRestClient(cadastroBaseRestClient, "/api/v1/fornecedores/nomes");
        this.transactionManager = transactionManager;
        this.repository = repository;
        this.smtp = host.isBlank() ? null : new SmtpCliente(host, porta, seguranca, usuario, senha, remetente, "Compras");
        if (smtp != null) {
            smtp.validar();
        }
    }

    public byte[] pdf(Long pedidoId) {
        Documento d = montar(pedidoId);
        PedidoCompraResponse p = d.pedido();
        boolean semValidade = p.situacao() == SituacaoPedidoCompra.RASCUNHO
                || p.situacao() == SituacaoPedidoCompra.AGUARDANDO_APROVACAO || p.situacao() == SituacaoPedidoCompra.CANCELADO;
        Map<String, Object> parametros = new HashMap<>();
        parametros.put("P_TITULO", "Pedido de Compra #" + p.id()
                + (semValidade ? " (" + p.situacao().name().replace('_', ' ') + ")" : ""));
        parametros.put("P_FORNECEDOR", d.fornecedor());
        parametros.put("P_DADOS", "Data: " + data(p.dataPedido()) + "   |   Entrega prevista: " + data(p.dataPrevistaEntrega())
                + "   |   Frete: " + (p.tipoFrete() == null ? "-" : p.tipoFrete().name())
                + "   |   Parcelas: " + (p.quantidadeParcelas() == null ? "-" : p.quantidadeParcelas()));
        parametros.put("P_ENTREGA", texto("Local de entrega: ", p.localEntrega()) + texto("   Contato: ", p.contato()));
        parametros.put("P_OBSERVACAO", texto("Observação: ", p.observacao()));
        parametros.put("P_TOTAIS", totais(p));
        return reportEngine.gerar(getClass().getClassLoader(), "reports/pedido-compra.jrxml", d.linhas(), parametros,
                ReportFormat.PDF);
    }

    public PedidoCompraResponse enviarEmail(Long pedidoId, String destinatario, String mensagem) {
        Documento d = montar(pedidoId);
        PedidoCompraResponse p = d.pedido();
        if (p.situacao() != SituacaoPedidoCompra.ENVIADO && p.situacao() != SituacaoPedidoCompra.PARCIALMENTE_RECEBIDO) {
            throw new ConflictException(ComprasErrorCode.PEDIDO_SITUACAO_INVALIDA,
                    "Só um pedido enviado (aprovado) e ainda em aberto vai por e-mail ao fornecedor");
        }
        if (smtp == null) {
            throw new BusinessException(ComprasErrorCode.EMAIL_NAO_CONFIGURADO);
        }
        String para = destinatario != null && !destinatario.isBlank() ? destinatario.trim()
                : cadastroClient.exigirFornecedor(p.fornecedorId()).email();
        if (para == null || para.isBlank()) {
            throw new BusinessException(ComprasErrorCode.EMAIL_SEM_DESTINATARIO);
        }
        try {
            smtp.enviar(para, "Pedido de compra #" + p.id(), corpo(d, mensagem), null, null, null);
        } catch (RuntimeException e) {
            throw new BusinessException(ComprasErrorCode.EMAIL_FALHOU, "Não foi possível enviar o e-mail: " + e.getMessage());
        }
        return new TransactionTemplate(transactionManager).execute(status -> {
            var pedido = repository.findById(pedidoId).orElseThrow();
            pedido.setEmailEnviadoEm(Instant.now());
            pedido.setEmailEnviadoPara(para);
            return pedidoService.buscarPorId(pedidoId);
        });
    }

    static String corpo(Documento d, String mensagem) {
        PedidoCompraResponse p = d.pedido();
        StringBuilder b = new StringBuilder();
        if (mensagem != null && !mensagem.isBlank()) {
            b.append(mensagem.trim()).append("\n\n");
        }
        b.append("Pedido de compra #").append(p.id()).append(" - ").append(d.fornecedor()).append('\n')
                .append("Data: ").append(data(p.dataPedido())).append("  Entrega prevista: ")
                .append(data(p.dataPrevistaEntrega())).append("\n\n");
        d.linhas().forEach(l -> b.append(l.sequencia()).append(". ").append(l.produto()).append("  ")
                .append(numero(l.quantidade())).append(" x ").append(moeda(l.valorUnitario())).append(" = ")
                .append(moeda(l.valorTotal())).append('\n'));
        b.append('\n').append(totais(p));
        if (p.observacao() != null && !p.observacao().isBlank()) {
            b.append("\n\nObservação: ").append(p.observacao());
        }
        return b.toString();
    }

    private Documento montar(Long pedidoId) {
        PedidoCompraResponse pedido = pedidoService.buscarPorId(pedidoId);
        Map<Long, String> nomes = NomeResolver.resolver(produtos,
                pedido.itens().stream().map(PedidoCompraItemResponse::produtoId).toList());
        List<Linha> linhas = new ArrayList<>();
        for (PedidoCompraItemResponse item : pedido.itens()) {
            linhas.add(new Linha(linhas.size() + 1, NomeResolver.nomeOuId(nomes, item.produtoId()), item.quantidade(),
                    item.valorUnitario(), item.valorDesconto(), item.valorTotal()));
        }
        return new Documento(pedido, NomeResolver.nomeUnico(fornecedores, pedido.fornecedorId()), linhas);
    }

    private static String totais(PedidoCompraResponse p) {
        return "Subtotal: " + moeda(p.valorSubtotal()) + "   Desconto: " + moeda(p.valorDesconto()) + "   Frete: "
                + moeda(p.valorFrete()) + "   Seguro: " + moeda(p.valorSeguro()) + "   Outras despesas: "
                + moeda(p.valorOutrasDespesas()) + "   TOTAL: " + moeda(p.valorTotal());
    }

    private static String moeda(BigDecimal v) {
        return NumberFormat.getCurrencyInstance(PT_BR).format(v == null ? BigDecimal.ZERO : v).replace('\u00a0', ' ');
    }

    private static String numero(BigDecimal v) {
        return NumberFormat.getNumberInstance(PT_BR).format(v);
    }

    private static String data(LocalDate d) {
        return d == null ? "-" : d.format(DATA);
    }

    private static String texto(String rotulo, String valor) {
        return valor == null || valor.isBlank() ? "" : rotulo + valor;
    }
}
