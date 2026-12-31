package br.com.cactusdigital.erp.fiscal.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.common.report.ReportEngine;
import br.com.cactusdigital.erp.common.report.ReportFormat;
import br.com.cactusdigital.erp.fiscal.client.CadastroClient;
import br.com.cactusdigital.erp.fiscal.client.LojaVirtualClient;
import br.com.cactusdigital.erp.fiscal.client.dto.PedidoLojaClienteDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaConfiguracaoFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaFiscalDTO;
import br.com.cactusdigital.erp.fiscal.entity.AmbienteFiscal;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalConsumidor;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalConsumidorItem;
import br.com.cactusdigital.erp.fiscal.entity.SituacaoNotaFiscal;
import br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode;
import com.fincatto.documentofiscal.DFUnidadeFederativa;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import java.awt.image.BufferedImage;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.NumberFormat;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * DANFCE (PDF em bobina de 80 mm) de uma NFC-e AUTORIZADA, com QR Code versão 2 (emissão normal):
 * {@code url?p=chave|2|tpAmb|idCSC|SHA1(chave|2|tpAmb|idCSC+CSC)}. As URLs de QR Code e de consulta são as oficiais de
 * cada SEFAZ por ambiente (tabela da biblioteca de NF-e); {@code cactus.fiscal.nfce.url-qrcode.<UF>} /
 * {@code url-consulta.<UF>} sobrepõem. Sem o CSC da empresa o PDF é recusado, nunca sai com QR inventado. A nota válida
 * é o XML. Divisões do Manual do DANFE NFC-e: cabeçalho, itens, totais/pagamento, consulta, consumidor, identificação,
 * QR Code e mensagem de homologação.
 */
@Service
@EnableConfigurationProperties(DanfceService.Urls.class)
public class DanfceService {

    @ConfigurationProperties(prefix = "cactus.fiscal.nfce")
    public record Urls(Map<String, String> urlQrcode, Map<String, String> urlConsulta) {
    }

    private static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss").withZone(ZoneId.of("America/Sao_Paulo"));

    /** Linha do relatório (o ReportEngine só aceita records). */
    public record Linha(String codigo, String descricao, java.math.BigDecimal quantidade, java.math.BigDecimal valorUnitario,
                        java.math.BigDecimal valorTotal) {
    }

    private final NotaFiscalConsumidorService notaService;
    private final CadastroClient cadastroClient;
    private final ReportEngine reportEngine;
    private final Urls urls;
    private final LojaVirtualClient lojaVirtualClient;

    public DanfceService(NotaFiscalConsumidorService notaService, CadastroClient cadastroClient, ReportEngine reportEngine, Urls urls,
                         LojaVirtualClient lojaVirtualClient) {
        this.notaService = notaService;
        this.cadastroClient = cadastroClient;
        this.reportEngine = reportEngine;
        this.urls = urls;
        this.lojaVirtualClient = lojaVirtualClient;
    }

    @Transactional(readOnly = true)
    public byte[] gerar(Long notaId) {
        NotaFiscalConsumidor nota = notaService.buscarEntidade(notaId);
        if (nota.getSituacao() != SituacaoNotaFiscal.AUTORIZADA || nota.getChaveAcesso() == null
                || !nota.getChaveAcesso().matches("\\d{44}")) {
            throw new ConflictException(FiscalErrorCode.NOTA_FISCAL_SITUACAO_INVALIDA, "Só NFC-e AUTORIZADA, com chave de acesso, tem DANFCE");
        }
        EmpresaFiscalDTO emitente = cadastroClient.buscarEmpresa(nota.getEmpresaId());
        EmpresaConfiguracaoFiscalDTO configuracao = cadastroClient.buscarConfiguracaoFiscal(nota.getEmpresaId());
        if (vazio(configuracao.csc()) || vazio(configuracao.cscIdToken())) {
            throw new BusinessException(FiscalErrorCode.DANFCE_NAO_CONFIGURADO, "Configure o CSC e o Id do CSC na empresa");
        }
        boolean producao = nota.getAmbiente() == AmbienteFiscal.PRODUCAO;
        DFUnidadeFederativa uf = uf(emitente.uf());
        String urlQrcode = url(urls.urlQrcode(), emitente.uf(), producao ? uf.getQrCodeProducao() : uf.getQrCodeHomologacao());
        String urlConsulta = url(urls.urlConsulta(), emitente.uf(),
                producao ? uf.getConsultaChaveAcessoProducao() : uf.getConsultaChaveAcessoHomologacao());
        if (vazio(urlQrcode) || vazio(urlConsulta)) {
            throw new BusinessException(FiscalErrorCode.DANFCE_NAO_CONFIGURADO,
                    "Configure as URLs de QR Code/consulta da UF " + emitente.uf());
        }
        String conteudoQr = conteudoQrCode(urlQrcode, nota.getChaveAcesso(), producao ? 1 : 2, configuracao.cscIdToken(), configuracao.csc());
        PedidoLojaClienteDTO pedido = lojaVirtualClient.buscarPedido(nota.getPedidoId());

        NumberFormat moeda = NumberFormat.getCurrencyInstance(Locale.of("pt", "BR"));
        Map<String, Object> p = new HashMap<>();
        p.put("P_EMITENTE", emitente.razaoSocial());
        p.put("P_EMITENTE_DOC", "CNPJ " + cnpj(emitente.cnpj()) + "  IE "
                + (emitente.inscricaoEstadual() == null ? "—" : emitente.inscricaoEstadual()));
        p.put("P_EMITENTE_END", emitente.logradouro() + ", " + emitente.numero() + " - " + emitente.bairro() + " - "
                + emitente.municipio() + "/" + emitente.uf());
        p.put("P_HOMOLOGACAO", producao ? "" : "EMITIDA EM AMBIENTE DE HOMOLOGAÇÃO - SEM VALOR FISCAL");
        BigDecimal itens = nota.getItens().stream().map(NotaFiscalConsumidorItem::getValorTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal diferenca = nota.getValorTotal().subtract(itens);
        StringBuilder rotulos = new StringBuilder("Qtde. total de itens\nValor total dos itens");
        StringBuilder valores = new StringBuilder().append(nota.getItens().size()).append('\n').append(moeda.format(itens));
        if (diferenca.signum() != 0) {
            rotulos.append('\n').append(diferenca.signum() > 0 ? "Acréscimo / frete" : "Desconto");
            valores.append('\n').append(moeda.format(diferenca));
        }
        rotulos.append("\nVALOR A PAGAR\nFORMA DE PAGAMENTO\n").append(meioPagamento(pedido.formaPagamento()));
        valores.append('\n').append(moeda.format(nota.getValorTotal())).append("\nVALOR PAGO\n").append(moeda.format(nota.getValorTotal()));
        p.put("P_TOTAIS_ROTULOS", rotulos.toString());
        p.put("P_TOTAIS_VALORES", valores.toString());
        p.put("P_CONSUMIDOR", consumidor(pedido));
        p.put("P_NUMERO_SERIE", "NFC-e nº " + nota.getNumero() + "  Série " + nota.getSerie() + "  "
                + (nota.getDataEmissao() == null ? "" : DATA_HORA.format(nota.getDataEmissao())));
        p.put("P_PROTOCOLO", "Protocolo de autorização: " + (nota.getProtocoloAutorizacao() == null ? "—" : nota.getProtocoloAutorizacao()));
        p.put("P_URL_CONSULTA", urlConsulta);
        p.put("P_CHAVE", DanfeNfeService.formatarChave(nota.getChaveAcesso()));
        p.put("P_QRCODE", imagemQr(conteudoQr));
        var linhas = nota.getItens().stream()
                .map(i -> new Linha(String.valueOf(i.getVarianteProdutoLojaId() == null ? i.getNumeroItem() : i.getVarianteProdutoLojaId()),
                        i.getDescricao(), i.getQuantidade(), i.getValorUnitario(), i.getValorTotal()))
                .toList();
        return reportEngine.gerar(getClass().getClassLoader(), "reports/danfce.jrxml", linhas, p, ReportFormat.PDF);
    }

    private static String consumidor(PedidoLojaClienteDTO pedido) {
        String documento = pedido.clienteCpf() == null ? "" : pedido.clienteCpf().replaceAll("\\D", "");
        if (documento.isEmpty()) {
            return "CONSUMIDOR NÃO IDENTIFICADO";
        }
        String rotulo = documento.length() > 11 ? "CONSUMIDOR CNPJ " + cnpj(documento)
                : "CONSUMIDOR CPF " + documento.replaceFirst("^(\\d{3})(\\d{3})(\\d{3})(\\d{2})$", "$1.$2.$3-$4");
        return vazio(pedido.clienteNome()) ? rotulo : rotulo + "\n" + pedido.clienteNome();
    }

    private static String cnpj(String v) {
        return v == null ? "—" : v.replaceFirst("^(\\w{2})(\\w{3})(\\w{3})(\\w{4})(\\d{2})$", "$1.$2.$3/$4-$5");
    }

    private static String meioPagamento(String forma) {
        return switch (NfceIniBuilder.codigoMeioPagamento(forma)) {
            case "17" -> "PIX";
            case "03" -> "Cartão de Crédito";
            case "15" -> "Boleto Bancário";
            default -> "Outros";
        };
    }

    private static DFUnidadeFederativa uf(String sigla) {
        try {
            return DFUnidadeFederativa.valueOfCodigo(sigla);
        } catch (RuntimeException ex) {
            throw new BusinessException(FiscalErrorCode.DANFCE_NAO_CONFIGURADO, "UF do emitente inválida: " + sigla);
        }
    }

    static String conteudoQrCode(String url, String chave, int tpAmb, String idCsc, String csc) {
        String id = idCsc.trim().replaceFirst("^0+(?=\\d)", "");
        String parametros = chave + "|2|" + tpAmb + "|" + id;
        try {
            byte[] hash = MessageDigest.getInstance("SHA-1").digest((parametros + csc.trim()).getBytes(StandardCharsets.UTF_8));
            return url + (url.contains("?p=") ? "" : "?p=") + parametros + "|" + HexFormat.of().withUpperCase().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    static BufferedImage imagemQr(String conteudo) {
        try {
            BitMatrix matriz = new QRCodeWriter().encode(conteudo, BarcodeFormat.QR_CODE, 300, 300,
                    Map.of(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M, EncodeHintType.MARGIN, 2));
            BufferedImage imagem = new BufferedImage(matriz.getWidth(), matriz.getHeight(), BufferedImage.TYPE_INT_RGB);
            for (int x = 0; x < matriz.getWidth(); x++) {
                for (int y = 0; y < matriz.getHeight(); y++) {
                    imagem.setRGB(x, y, matriz.get(x, y) ? 0x000000 : 0xFFFFFF);
                }
            }
            return imagem;
        } catch (WriterException ex) {
            throw new IllegalStateException("QR Code não pôde ser gerado", ex);
        }
    }

    private static String url(Map<String, String> mapa, String uf, String oficial) {
        if (mapa == null || uf == null) {
            return oficial;
        }
        return mapa.entrySet().stream().filter(e -> e.getKey().equalsIgnoreCase(uf) && !vazio(e.getValue())).map(Map.Entry::getValue)
                .findFirst().orElse(oficial);
    }

    private static boolean vazio(String valor) {
        return valor == null || valor.isBlank();
    }
}
