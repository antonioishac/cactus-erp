package br.com.cactuserp.pdv.service.fiscal;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.Normalizer;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * DANFE NFC-e (bobina de 80 mm, 42 colunas) montado a partir do próprio XML assinado, para o papel nunca divergir do
 * documento. Divisões do Manual do DANFE NFC-e: cabeçalho, itens, totais e pagamento, consulta por chave,
 * consumidor, identificação/protocolo, QR Code e mensagens fiscais (homologação, contingência, via).
 * Componente puro: devolve blocos; quem desenha é a impressora ({@code ImpressaoService}) ou o teste.
 */
public final class DanfceCupom {

    public static final int COLUNAS = 42;
    public static final String VIA_CONSUMIDOR = "Via Consumidor";
    public static final String VIA_ESTABELECIMENTO = "Via Estabelecimento";

    private static final Map<String, String> MEIOS = Map.ofEntries(Map.entry("01", "Dinheiro"), Map.entry("02", "Cheque"),
            Map.entry("03", "Cartao de Credito"), Map.entry("04", "Cartao de Debito"), Map.entry("05", "Credito Loja"),
            Map.entry("10", "Vale Alimentacao"), Map.entry("11", "Vale Refeicao"), Map.entry("12", "Vale Presente"),
            Map.entry("13", "Vale Combustivel"), Map.entry("15", "Boleto Bancario"), Map.entry("16", "Deposito Bancario"),
            Map.entry("17", "PIX"), Map.entry("18", "Transferencia/Carteira Digital"), Map.entry("19", "Fidelidade/Cashback"),
            Map.entry("90", "Sem pagamento"), Map.entry("99", "Outros"));

    public enum Tipo { TEXTO, SEPARADOR, QRCODE }

    /** @param alinhamento 0 esquerda, 1 centro. Em {@link Tipo#QRCODE}, {@code texto} é o conteúdo do QR. */
    public record Bloco(Tipo tipo, String texto, int alinhamento, boolean negrito) {
    }

    private final List<Bloco> blocos = new ArrayList<>();

    private DanfceCupom() {
    }

    /**
     * @param xml {@code nfeProc} (autorizada) ou {@code enviNFe} assinado (contingência).
     * @param via em contingência offline, "Via Consumidor" / "Via Estabelecimento"; {@code null} caso contrário.
     */
    public static List<Bloco> montar(String xml, String via) {
        Document doc = ler(xml);
        DanfceCupom d = new DanfceCupom();
        Element ide = primeiro(doc, "ide");
        Element emit = primeiro(doc, "emit");
        Element ender = primeiro(emit, "enderEmit");
        boolean homologacao = "2".equals(texto(ide, "tpAmb"));
        boolean contingencia = "9".equals(texto(ide, "tpEmis"));
        String protocolo = texto(primeiro(doc, "protNFe"), "nProt");

        d.centro("CNPJ " + cnpj(texto(emit, "CNPJ")) + "  IE " + texto(emit, "IE"), false);
        d.centro(texto(emit, "xNome"), true);
        d.centro(texto(ender, "xLgr") + ", " + texto(ender, "nro") + " " + texto(ender, "xCpl") + " - " + texto(ender, "xBairro"), false);
        d.centro(texto(ender, "xMun") + " - " + texto(ender, "UF"), false);
        d.separador();
        d.centro("DANFE NFC-e - Documento Auxiliar da", true);
        d.centro("Nota Fiscal de Consumidor Eletronica", true);
        d.avisos(homologacao, contingencia, protocolo);
        d.separador();

        d.linha("CODIGO DESCRICAO", false);
        d.linha(colunas("  QTDE UN x VL UNIT", "VL TOTAL"), false);
        NodeList itens = doc.getElementsByTagNameNS("*", "det");
        for (int i = 0; i < itens.getLength(); i++) {
            Element prod = primeiro((Element) itens.item(i), "prod");
            d.quebrada(texto(prod, "cProd") + " " + texto(prod, "xProd"));
            d.linha(colunas("  " + quantidade(texto(prod, "qCom")) + " " + texto(prod, "uCom") + " x " + unitario(texto(prod, "vUnCom")),
                    valor(texto(prod, "vProd"))), false);
        }
        d.separador();

        Element total = primeiro(doc, "ICMSTot");
        BigDecimal desconto = numero(texto(total, "vDesc"));
        BigDecimal acrescimo = numero(texto(total, "vOutro"));
        d.linha(colunas("Qtde. total de itens", String.valueOf(itens.getLength())), false);
        d.linha(colunas("Valor total R$", valor(texto(total, "vProd"))), false);
        if (desconto.signum() > 0) {
            d.linha(colunas("Desconto R$", "-" + moeda(desconto)), false);
        }
        if (acrescimo.signum() > 0) {
            d.linha(colunas("Acrescimo R$", moeda(acrescimo)), false);
        }
        d.linha(colunas("VALOR A PAGAR R$", valor(texto(total, "vNF"))), true);
        d.linha(colunas("FORMA DE PAGAMENTO", "VALOR PAGO R$"), false);
        NodeList pagamentos = doc.getElementsByTagNameNS("*", "detPag");
        for (int i = 0; i < pagamentos.getLength(); i++) {
            Element p = (Element) pagamentos.item(i);
            String codigo = texto(p, "tPag");
            String nome = "99".equals(codigo) && !texto(p, "xPag").isEmpty() ? texto(p, "xPag") : MEIOS.getOrDefault(codigo, "Outros");
            d.linha(colunas(nome, valor(texto(p, "vPag"))), false);
        }
        String troco = texto(primeiro(doc, "pag"), "vTroco");
        if (!troco.isEmpty()) {
            d.linha(colunas("Troco R$", valor(troco)), false);
        }
        String tributos = texto(total, "vTotTrib");
        if (!tributos.isEmpty()) {
            d.quebrada("Tributos totais incidentes (Lei Federal 12.741/2012) R$ " + valor(tributos));
        }
        d.separador();

        String chave = primeiro(doc, "infNFe").getAttribute("Id").replaceFirst("^NFe", "");
        d.centro("Consulte pela Chave de Acesso em", true);
        d.centro(texto(primeiro(doc, "infNFeSupl"), "urlChave"), false);
        d.centro(chaveFormatada(chave), false);
        d.separador();

        Element dest = primeiro(doc, "dest");
        if (dest == null) {
            d.centro("CONSUMIDOR NAO IDENTIFICADO", true);
        } else {
            String cpf = texto(dest, "CPF");
            d.centro(cpf.isEmpty() ? "CONSUMIDOR CNPJ " + cnpj(texto(dest, "CNPJ")) : "CONSUMIDOR CPF " + cpf(cpf), true);
            if (!texto(dest, "xNome").isEmpty()) {
                d.centro(texto(dest, "xNome"), false);
            }
        }
        d.centro(String.format("NFC-e n. %09d Serie %03d", Long.parseLong(texto(ide, "nNF")), Integer.parseInt(texto(ide, "serie"))), true);
        d.centro("Emissao " + dataHora(texto(ide, "dhEmi")), false);
        if (via != null) {
            d.centro(via, true);
        }
        if (!protocolo.isEmpty()) {
            d.centro("Protocolo de autorizacao: " + protocolo, false);
            d.centro("Data de autorizacao " + dataHora(texto(primeiro(doc, "protNFe"), "dhRecbto")), false);
        }
        d.blocos.add(new Bloco(Tipo.QRCODE, texto(primeiro(doc, "infNFeSupl"), "qrCode"), 1, false));
        d.avisos(homologacao, contingencia, protocolo);
        String complementar = texto(primeiro(doc, "infAdic"), "infCpl");
        if (!complementar.isEmpty()) {
            d.quebrada(complementar);
        }
        return d.blocos;
    }

    private void avisos(boolean homologacao, boolean contingencia, String protocolo) {
        if (contingencia) {
            centro("EMITIDA EM CONTINGENCIA", true);
            if (protocolo.isEmpty()) {
                centro("Pendente de autorizacao", true);
            }
        }
        if (homologacao) {
            centro("EMITIDA EM AMBIENTE DE HOMOLOGACAO", true);
            centro("SEM VALOR FISCAL", true);
        }
    }

    private void linha(String texto, boolean negrito) {
        blocos.add(new Bloco(Tipo.TEXTO, semAcento(texto), 0, negrito));
    }

    private void centro(String texto, boolean negrito) {
        for (String parte : quebrar(texto)) {
            blocos.add(new Bloco(Tipo.TEXTO, parte, 1, negrito));
        }
    }

    private void quebrada(String texto) {
        quebrar(texto).forEach(parte -> linha(parte, false));
    }

    private void separador() {
        blocos.add(new Bloco(Tipo.SEPARADOR, "-".repeat(COLUNAS), 0, false));
    }

    private static List<String> quebrar(String texto) {
        List<String> linhas = new ArrayList<>();
        String resto = semAcento(texto).replaceAll("\\s+", " ").strip();
        while (resto.length() > COLUNAS) {
            int corte = resto.lastIndexOf(' ', COLUNAS);
            if (corte <= 0) corte = COLUNAS;
            linhas.add(resto.substring(0, corte).strip());
            resto = resto.substring(corte).strip();
        }
        linhas.add(resto);
        return linhas;
    }

    /** Esquerda e direita na mesma linha; a esquerda é cortada para o valor nunca quebrar. */
    private static String colunas(String esquerda, String direita) {
        String e = semAcento(esquerda);
        int espaco = COLUNAS - direita.length() - 1;
        if (e.length() > espaco) {
            e = e.substring(0, Math.max(espaco, 0));
        }
        return e + " ".repeat(Math.max(COLUNAS - e.length() - direita.length(), 1)) + direita;
    }

    /** A codepage da térmica varia por modelo; sem acento o texto sai legível em qualquer uma. */
    private static String semAcento(String texto) {
        return Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }

    private static BigDecimal numero(String valor) {
        return valor.isEmpty() ? BigDecimal.ZERO : new BigDecimal(valor);
    }

    private static DecimalFormat formato(String padrao) {
        return new DecimalFormat(padrao, DecimalFormatSymbols.getInstance(Locale.of("pt", "BR")));
    }

    private static String moeda(BigDecimal valor) {
        return formato("#,##0.00").format(valor.setScale(2, RoundingMode.HALF_UP));
    }

    private static String valor(String valor) {
        return moeda(numero(valor));
    }

    private static String unitario(String valor) {
        return formato("#,##0.00########").format(numero(valor));
    }

    private static String quantidade(String valor) {
        return formato("#,##0.####").format(numero(valor));
    }

    private static String dataHora(String iso) {
        return iso.isEmpty() ? "" : OffsetDateTime.parse(iso).format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss"));
    }

    static String chaveFormatada(String chave) {
        return chave.replaceAll("(.{4})(?=.)", "$1 ");
    }

    private static String cnpj(String v) {
        return v.replaceFirst("^(\\w{2})(\\w{3})(\\w{3})(\\w{4})(\\d{2})$", "$1.$2.$3/$4-$5");
    }

    private static String cpf(String v) {
        return v.replaceFirst("^(\\d{3})(\\d{3})(\\d{3})(\\d{2})$", "$1.$2.$3-$4");
    }

    private static Document ler(String xml) {
        try {
            DocumentBuilderFactory fabrica = DocumentBuilderFactory.newInstance();
            fabrica.setNamespaceAware(true);
            fabrica.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            return fabrica.newDocumentBuilder().parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("XML da NFC-e ilegível para o DANFE: " + ex.getMessage(), ex);
        }
    }

    private static Element primeiro(Document doc, String nome) {
        return (Element) doc.getElementsByTagNameNS("*", nome).item(0);
    }

    private static Element primeiro(Element pai, String nome) {
        return pai == null ? null : (Element) pai.getElementsByTagNameNS("*", nome).item(0);
    }

    private static String texto(Element pai, String nome) {
        Element e = primeiro(pai, nome);
        return e == null ? "" : e.getTextContent().strip();
    }
}
