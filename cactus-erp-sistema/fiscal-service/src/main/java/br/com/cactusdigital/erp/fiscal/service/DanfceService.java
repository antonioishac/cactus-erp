package br.com.cactusdigital.erp.fiscal.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.common.report.ReportEngine;
import br.com.cactusdigital.erp.common.report.ReportFormat;
import br.com.cactusdigital.erp.fiscal.client.CadastroClient;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaConfiguracaoFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaFiscalDTO;
import br.com.cactusdigital.erp.fiscal.entity.AmbienteFiscal;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalConsumidor;
import br.com.cactusdigital.erp.fiscal.entity.SituacaoNotaFiscal;
import br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import java.awt.image.BufferedImage;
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
 * {@code url?p=chave|2|tpAmb|idCSC|SHA1(chave|2|tpAmb|idCSC+CSC)}. As URLs de QR Code e de consulta são de cada SEFAZ e
 * vêm de configuração ({@code cactus.fiscal.nfce.url-qrcode.<UF>} / {@code url-consulta.<UF>}); sem elas ou sem o CSC da
 * empresa o PDF é recusado, nunca sai com QR inventado. A nota válida é o XML.
 */
@Service
@EnableConfigurationProperties(DanfceService.Urls.class)
public class DanfceService {

    @ConfigurationProperties(prefix = "cactus.fiscal.nfce")
    public record Urls(Map<String, String> urlQrcode, Map<String, String> urlConsulta) {
    }

    private static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss").withZone(ZoneId.of("America/Sao_Paulo"));

    /** Linha do relatório (o ReportEngine só aceita records). */
    public record Linha(Integer numeroItem, String descricao, java.math.BigDecimal quantidade, java.math.BigDecimal valorUnitario,
                        java.math.BigDecimal valorTotal) {
    }

    private final NotaFiscalConsumidorService notaService;
    private final CadastroClient cadastroClient;
    private final ReportEngine reportEngine;
    private final Urls urls;

    public DanfceService(NotaFiscalConsumidorService notaService, CadastroClient cadastroClient, ReportEngine reportEngine, Urls urls) {
        this.notaService = notaService;
        this.cadastroClient = cadastroClient;
        this.reportEngine = reportEngine;
        this.urls = urls;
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
        String urlQrcode = url(urls.urlQrcode(), emitente.uf());
        String urlConsulta = url(urls.urlConsulta(), emitente.uf());
        if (vazio(urlQrcode) || vazio(urlConsulta) || vazio(configuracao.csc()) || vazio(configuracao.cscIdToken())) {
            throw new BusinessException(FiscalErrorCode.DANFCE_NAO_CONFIGURADO,
                    "Configure o CSC e o Id do CSC na empresa e as URLs de QR Code/consulta da UF " + emitente.uf());
        }
        boolean producao = nota.getAmbiente() == AmbienteFiscal.PRODUCAO;
        String conteudoQr = conteudoQrCode(urlQrcode, nota.getChaveAcesso(), producao ? 1 : 2, configuracao.cscIdToken(), configuracao.csc());

        NumberFormat moeda = NumberFormat.getCurrencyInstance(Locale.of("pt", "BR"));
        Map<String, Object> p = new HashMap<>();
        p.put("P_EMITENTE", emitente.razaoSocial());
        p.put("P_EMITENTE_DOC", "CNPJ " + emitente.cnpj() + "  IE " + (emitente.inscricaoEstadual() == null ? "—" : emitente.inscricaoEstadual()));
        p.put("P_EMITENTE_END", emitente.logradouro() + ", " + emitente.numero() + " - " + emitente.bairro() + " - "
                + emitente.municipio() + "/" + emitente.uf());
        p.put("P_HOMOLOGACAO", producao ? "" : "EMITIDA EM AMBIENTE DE HOMOLOGAÇÃO - SEM VALOR FISCAL");
        p.put("P_NUMERO_SERIE", "NFC-e nº " + nota.getNumero() + "  Série " + nota.getSerie() + "  "
                + (nota.getDataEmissao() == null ? "" : DATA_HORA.format(nota.getDataEmissao())));
        p.put("P_TOTAL", moeda.format(nota.getValorTotal()));
        p.put("P_PROTOCOLO", "Protocolo de autorização: " + (nota.getProtocoloAutorizacao() == null ? "—" : nota.getProtocoloAutorizacao()));
        p.put("P_URL_CONSULTA", urlConsulta);
        p.put("P_CHAVE", DanfeNfeService.formatarChave(nota.getChaveAcesso()));
        p.put("P_QRCODE", imagemQr(conteudoQr));
        var linhas = nota.getItens().stream()
                .map(i -> new Linha(i.getNumeroItem(), i.getDescricao(), i.getQuantidade(), i.getValorUnitario(), i.getValorTotal()))
                .toList();
        return reportEngine.gerar(getClass().getClassLoader(), "reports/danfce.jrxml", linhas, p, ReportFormat.PDF);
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

    private static String url(Map<String, String> mapa, String uf) {
        if (mapa == null || uf == null) {
            return null;
        }
        return mapa.entrySet().stream().filter(e -> e.getKey().equalsIgnoreCase(uf)).map(Map.Entry::getValue).findFirst().orElse(null);
    }

    private static boolean vazio(String valor) {
        return valor == null || valor.isBlank();
    }
}
