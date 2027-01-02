package br.com.cactusdigital.erp.vendas.service;

import br.com.cactusdigital.erp.common.email.SmtpCliente;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.vendas.dto.VendaOrcamentoResponse;
import br.com.cactusdigital.erp.vendas.entity.SituacaoOrcamento;
import br.com.cactusdigital.erp.vendas.exception.VendasErrorCode;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Proposta comercial por e-mail. O corpo leva os itens; o PDF é baixado pela tela (o SMTP do common não anexa). */
@Service
public class PropostaEmailService {

    private final VendaOrcamentoService orcamentoService;
    private final RelatorioVendasNomesService nomesService;
    private final SmtpCliente smtp;

    public PropostaEmailService(VendaOrcamentoService orcamentoService, RelatorioVendasNomesService nomesService,
            @Value("${cactus.vendas.email.smtp.host:}") String host,
            @Value("${cactus.vendas.email.smtp.port:587}") int porta,
            @Value("${cactus.vendas.email.smtp.security:STARTTLS}") String seguranca,
            @Value("${cactus.vendas.email.smtp.user:}") String usuario,
            @Value("${cactus.vendas.email.smtp.password:}") String senha,
            @Value("${cactus.vendas.email.from:}") String remetente) {
        this.orcamentoService = orcamentoService;
        this.nomesService = nomesService;
        this.smtp = host.isBlank() ? null : new SmtpCliente(host, porta, seguranca, usuario, senha, remetente, "Vendas");
        if (smtp != null) {
            smtp.validar();
        }
    }

    public void enviar(Long orcamentoId, String destinatario, String mensagem) {
        VendaOrcamentoResponse o = orcamentoService.buscarPorId(orcamentoId);
        if (o.situacao() != SituacaoOrcamento.ENVIADO && o.situacao() != SituacaoOrcamento.APROVADO) {
            throw new ConflictException(VendasErrorCode.ORCAMENTO_SITUACAO_INVALIDA,
                    "Só orçamento enviado ou aprovado vai por e-mail ao cliente");
        }
        if (smtp == null) {
            throw new BusinessException(VendasErrorCode.EMAIL_NAO_CONFIGURADO);
        }
        String titulo = "Orçamento " + (o.codigo() != null && !o.codigo().isBlank() ? o.codigo() : "nº " + o.id());
        try {
            smtp.enviar(destinatario.trim(), titulo, corpo(titulo, o, nomesService.itensOrcamento(o.itens()), mensagem),
                    null, null, null);
        } catch (RuntimeException e) {
            throw new BusinessException(VendasErrorCode.EMAIL_FALHOU, "Não foi possível enviar o e-mail: " + e.getMessage());
        }
    }

    static String corpo(String titulo, VendaOrcamentoResponse o, List<Map<String, Object>> itens, String mensagem) {
        StringBuilder b = new StringBuilder();
        if (mensagem != null && !mensagem.isBlank()) {
            b.append(mensagem.trim()).append("\n\n");
        }
        b.append(titulo);
        if (o.validade() != null) {
            b.append(" - válido até ").append(o.validade().format(DateTimeFormatter.ofPattern("dd/MM/yyyy")));
        }
        b.append("\n\n");
        for (Map<String, Object> item : itens) {
            b.append(item.get("produtoNome")).append("  ").append(numero((BigDecimal) item.get("quantidade")))
                    .append(" x ").append(moeda((BigDecimal) item.get("valorUnitario")))
                    .append(" = ").append(moeda((BigDecimal) item.get("valorTotal"))).append('\n');
        }
        b.append("\nSubtotal: ").append(moeda(o.valorSubtotal())).append("\nDesconto: ").append(moeda(o.valorDesconto()))
                .append("\nFrete: ").append(moeda(o.valorFrete())).append("\nTotal: ").append(moeda(o.valorTotal()));
        return b.toString();
    }

    private static String moeda(BigDecimal v) {
        return NumberFormat.getCurrencyInstance(Locale.of("pt", "BR")).format(v == null ? BigDecimal.ZERO : v).replace('\u00a0', ' ');
    }

    private static String numero(BigDecimal v) {
        return NumberFormat.getNumberInstance(Locale.of("pt", "BR")).format(v);
    }
}
