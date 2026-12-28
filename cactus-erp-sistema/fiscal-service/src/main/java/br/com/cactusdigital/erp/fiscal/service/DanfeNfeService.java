package br.com.cactusdigital.erp.fiscal.service;

import br.com.cactusdigital.erp.common.report.ReportEngine;
import br.com.cactusdigital.erp.common.report.ReportFormat;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.fiscal.client.CadastroClient;
import br.com.cactusdigital.erp.fiscal.client.dto.ClienteFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaFiscalDTO;
import br.com.cactusdigital.erp.fiscal.dto.NotaFiscalEletronicaItemResponse;
import br.com.cactusdigital.erp.fiscal.dto.NotaFiscalEletronicaResponse;
import br.com.cactusdigital.erp.fiscal.entity.SituacaoNotaFiscal;
import br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * DANFE (PDF) de uma NF-e já autorizada ou cancelada: canhoto, chave formatada com código de barras Code 128C, emitente,
 * destinatário, itens, quadro de impostos, transportador e protocolo. NF-e não leva QR Code (só a NFC-e). A nota válida
 * continua sendo o XML. Emitente e destinatário vêm do cadastro-base-service; se o destinatário não puder ser
 * resolvido, o PDF sai com o id em vez de falhar.
 */
@Service
@RequiredArgsConstructor
public class DanfeNfeService {

    private static final Set<SituacaoNotaFiscal> IMPRIMIVEIS = EnumSet.of(SituacaoNotaFiscal.AUTORIZADA, SituacaoNotaFiscal.CANCELADA);
    private static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(ZoneId.of("America/Sao_Paulo"));
    private static final Locale PT_BR = Locale.of("pt", "BR");

    private final NotaFiscalEletronicaService notaService;
    private final CadastroClient cadastroClient;
    private final ReportEngine reportEngine;

    @Transactional(readOnly = true)
    public byte[] gerar(Long notaId) {
        NotaFiscalEletronicaResponse nota = notaService.buscarPorId(notaId);
        if (!IMPRIMIVEIS.contains(nota.situacao())) {
            throw new ConflictException(FiscalErrorCode.NOTA_FISCAL_SITUACAO_INVALIDA,
                    "Só NF-e AUTORIZADA ou CANCELADA tem DANFE (situação atual: " + nota.situacao() + ")");
        }
        Map<String, Object> p = new HashMap<>();
        EmpresaFiscalDTO emitente = cadastroClient.buscarEmpresa(nota.empresaId());
        p.put("P_EMITENTE", emitente.razaoSocial());
        p.put("P_EMITENTE_DOC", emitente.cnpj());
        p.put("P_EMITENTE_END", endereco(emitente));
        String destinatario = nota.pedidoId() != null ? "Comprador da loja virtual — pedido #" + nota.pedidoId()
                : "Cliente #" + nota.clienteId();
        String destinatarioDoc = "";
        String destinatarioIe = "";
        String destinatarioEnd = "";
        if (nota.clienteId() != null) {
            try {
                ClienteFiscalDTO cliente = cadastroClient.buscarCliente(nota.clienteId());
                destinatario = cliente.nome();
                destinatarioDoc = (cliente.tipoPessoa() != null && cliente.tipoPessoa().startsWith("J") ? "CNPJ " : "CPF ") + cliente.documento();
                destinatarioIe = cliente.inscricaoEstadual() == null || cliente.inscricaoEstadual().isBlank() ? "" : "IE " + cliente.inscricaoEstadual();
                if (cliente.enderecos() != null && !cliente.enderecos().isEmpty()) {
                    var e = cliente.enderecos().get(0);
                    destinatarioEnd = String.join(", ", partes(e.logradouro(), e.numero(), e.bairro(),
                            e.municipio() == null ? null : e.municipio() + "/" + e.uf(), e.cep()));
                }
            } catch (RuntimeException ex) {
                // destinatário não resolvido: imprime o id, não derruba o PDF
            }
        }
        p.put("P_DESTINATARIO", destinatario);
        p.put("P_DESTINATARIO_DOC", destinatarioDoc);
        p.put("P_DESTINATARIO_IE", destinatarioIe);
        p.put("P_DESTINATARIO_END", destinatarioEnd);
        p.put("P_EMITENTE_IE", emitente.inscricaoEstadual() == null ? "—" : emitente.inscricaoEstadual());
        p.put("P_CHAVE_FORMATADA", formatarChave(nota.chaveAcesso()));
        p.put("P_IBS", moeda(nota.valorIbs()));
        p.put("P_CBS", moeda(nota.valorCbs()));
        p.put("P_NUMERO_SERIE", nota.numero() + " / série " + nota.serie());
        p.put("P_EMISSAO", nota.dataEmissao() == null ? "—" : DATA_HORA.format(nota.dataEmissao()));
        p.put("P_CHAVE", nota.chaveAcesso());
        p.put("P_CODIGO_BARRAS", codigoBarras(nota.chaveAcesso()));
        p.put("P_PROTOCOLO", nota.protocoloAutorizacao() == null ? "—" : nota.protocoloAutorizacao());
        p.put("P_AMBIENTE", nota.ambiente() == null ? "" : (nota.ambiente().name().equals("PRODUCAO") ? "Produção" : "Homologação — sem valor fiscal"));
        p.put("P_SITUACAO", nota.situacao() == SituacaoNotaFiscal.CANCELADA ? "CANCELADA" : "AUTORIZADA");
        p.put("P_TOTAL", moeda(nota.valorTotal()));
        p.put("P_IBS_CBS", nota.valorIbs() == null && nota.valorCbs() == null ? ""
                : "IBS " + moeda(nota.valorIbs()) + "   |   CBS " + moeda(nota.valorCbs()) + "   (base " + moeda(nota.valorBaseIbsCbs()) + ")");
        p.put("P_TRANSPORTADOR", transportador(nota));
        p.put("P_TOTAL_PRODUTOS", moeda(soma(nota, NotaFiscalEletronicaItemResponse::valorTotal)));
        p.put("P_DESCONTO", moeda(soma(nota, NotaFiscalEletronicaItemResponse::valorDesconto)));
        // ICMS próprio só nos CST com destaque, como no grupo W02 do XML
        p.put("P_BASE_ICMS", moeda(soma(nota, i -> temDestaque(i) ? i.valorBaseIcms() : null)));
        p.put("P_ICMS", moeda(soma(nota, i -> temDestaque(i) ? i.valorIcms() : null)));
        p.put("P_BASE_ST", moeda(soma(nota, NotaFiscalEletronicaItemResponse::valorBaseSt)));
        p.put("P_ST", moeda(soma(nota, NotaFiscalEletronicaItemResponse::valorSt)));
        BigDecimal frete = soma(nota, NotaFiscalEletronicaItemResponse::valorFrete);
        p.put("P_FRETE", moeda(frete));
        // O XML sai sempre com seguro e outras despesas zerados
        p.put("P_SEGURO", moeda(BigDecimal.ZERO));
        p.put("P_OUTRAS", moeda(BigDecimal.ZERO));
        boolean devolucao = nota.notaOrigemId() != null;
        p.put("P_NATUREZA", devolucao ? "Devolucao de venda" : "Venda de mercadoria");
        p.put("P_TIPO", devolucao ? "0 - Entrada" : "1 - Saída");
        p.put("P_MOD_FRETE", nota.transportadoraId() != null || (nota.pedidoId() != null && frete.signum() > 0)
                ? "0 - Por conta do remetente (CIF)" : "9 - Sem transporte");
        p.put("P_INFO_COMPLEMENTAR", String.join("   ", partes(
                devolucao ? "Devolução referente à NF-e de chave " + formatarChave(nota.chaveReferenciada()) : null,
                nota.pedidoId() == null ? null : "Pedido da loja virtual #" + nota.pedidoId())));
        p.put("P_IPI", moeda(soma(nota, NotaFiscalEletronicaItemResponse::valorIpi)));
        p.put("P_PIS", moeda(soma(nota, NotaFiscalEletronicaItemResponse::valorPis)));
        p.put("P_COFINS", moeda(soma(nota, NotaFiscalEletronicaItemResponse::valorCofins)));
        p.put("P_DATA_SAIDA", nota.dataSaida() == null ? "—" : DATA_HORA.format(nota.dataSaida()));
        p.put("P_VOLUMES", nota.volumesQuantidade() == null && nota.volumesEspecie() == null ? "—"
                : String.join(" ", partes(nota.volumesQuantidade() == null ? null : nota.volumesQuantidade().toString(), nota.volumesEspecie())));
        p.put("P_PESO_LIQUIDO", peso(nota.pesoLiquido()));
        p.put("P_PESO_BRUTO", peso(nota.pesoBruto()));
        p.put("P_DATA_GERACAO", DATA_HORA.format(java.time.Instant.now()));
        return reportEngine.gerar(getClass().getClassLoader(), "reports/danfe-nfe.jrxml", nota.itens(), p, ReportFormat.PDF);
    }

    private static String peso(BigDecimal kg) {
        if (kg == null) {
            return "—";
        }
        NumberFormat formato = NumberFormat.getNumberInstance(PT_BR);
        formato.setMinimumFractionDigits(3);
        formato.setMaximumFractionDigits(3);
        return formato.format(kg);
    }

    private static BigDecimal soma(NotaFiscalEletronicaResponse nota,
                                   java.util.function.Function<NotaFiscalEletronicaItemResponse, BigDecimal> campo) {
        return nota.itens().stream().map(campo).filter(java.util.Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static boolean temDestaque(NotaFiscalEletronicaItemResponse item) {
        return item.cstIcms() != null && Set.of("00", "10", "20", "70").contains(item.cstIcms());
    }

    /** Nome e documento da transportadora; sem ela, o texto de frete sem transportador; falha de consulta não derruba o PDF. */
    private String transportador(NotaFiscalEletronicaResponse nota) {
        if (nota.transportadoraId() == null) {
            return "Sem transportador (retirada ou frete por conta do emitente)";
        }
        try {
            ClienteFiscalDTO t = cadastroClient.buscarTransportadora(nota.transportadoraId());
            String tipo = t.tipoPessoa() != null && t.tipoPessoa().startsWith("J") ? "CNPJ " : "CPF ";
            return t.nome() + (t.documento() == null ? "" : " — " + tipo + t.documento());
        } catch (RuntimeException ex) {
            return "Transportadora #" + nota.transportadoraId();
        }
    }

    /** Code 128 C da chave de acesso; sem chave de 44 dígitos (nota antiga/inconsistente) o campo fica em branco. */
    private static java.awt.Image codigoBarras(String chave) {
        if (chave == null || !chave.matches("\\d{44}")) {
            return null;
        }
        return Code128C.imagem(chave, 3, 60);
    }

    /** Chave de acesso em grupos de 4 dígitos, como no DANFE; fora do padrão de 44 dígitos sai como veio. */
    static String formatarChave(String chave) {
        if (chave == null || !chave.matches("\\d{44}")) {
            return chave == null ? "—" : chave;
        }
        return chave.replaceAll("(\\d{4})(?=\\d)", "$1 ");
    }

    private static String endereco(EmpresaFiscalDTO e) {
        return String.join(", ", partes(e.logradouro(), e.numero(), e.bairro(), e.municipio() == null ? null : e.municipio() + "/" + e.uf(), e.cep()));
    }

    private static String[] partes(String... valores) {
        return java.util.Arrays.stream(valores).filter(v -> v != null && !v.isBlank()).toArray(String[]::new);
    }

    private static String moeda(BigDecimal valor) {
        return valor == null ? "—" : NumberFormat.getCurrencyInstance(PT_BR).format(valor);
    }
}
