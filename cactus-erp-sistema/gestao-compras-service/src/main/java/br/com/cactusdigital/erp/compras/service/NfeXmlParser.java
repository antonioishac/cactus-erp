package br.com.cactusdigital.erp.compras.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.compras.exception.ComprasErrorCode;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;
import org.xml.sax.helpers.DefaultHandler;

/**
 * Lê o {@code nfeProc} (NF-e modelo 55 autorizada). O arquivo é dado não confiável: DOCTYPE e entidades são
 * recusados (XXE, "billion laughs"), o tamanho é limitado e cada campo é validado antes de virar registro.
 * A assinatura digital NÃO é conferida aqui; a situação na SEFAZ é consultada à parte (DF-e).
 */
@Component
public class NfeXmlParser {

    public static final int TAMANHO_MAXIMO = 2 * 1024 * 1024;

    public NfeLida ler(byte[] xml) {
        if (xml == null || xml.length == 0 || xml.length > TAMANHO_MAXIMO) {
            throw invalido("Arquivo vazio ou maior que 2 MB");
        }
        Element raiz = documento(xml).getDocumentElement();
        if ("resNFe".equals(raiz.getLocalName())) {
            throw invalido("Este é só o resumo da nota. Manifeste a ciência e baixe o XML completo");
        }
        if (!"nfeProc".equals(raiz.getLocalName())) {
            throw invalido("Envie o XML da NF-e com o protocolo de autorização (nfeProc)");
        }
        Element inf = obrigatorio(obrigatorio(raiz, "NFe"), "infNFe");
        Element protocolo = obrigatorio(obrigatorio(raiz, "protNFe"), "infProt");
        String chave = inf.getAttribute("Id").replaceFirst("^NFe", "");
        if (!chaveValida(chave) || !chave.equals(texto(protocolo, "chNFe"))) {
            throw invalido("Chave de acesso inválida ou diferente da chave do protocolo");
        }
        String cStat = texto(protocolo, "cStat");
        if (!"100".equals(cStat) && !"150".equals(cStat)) {
            throw new BusinessException(ComprasErrorCode.NFE_NAO_AUTORIZADA,
                    "A nota não está autorizada (cStat " + limpar(cStat, 3) + ")");
        }
        Element ide = obrigatorio(inf, "ide");
        if (!"55".equals(texto(ide, "mod"))) {
            throw invalido("Só NF-e modelo 55 dá entrada de mercadoria");
        }
        Element emit = obrigatorio(inf, "emit");
        Element endereco = filho(emit, "enderEmit");
        Element dest = obrigatorio(inf, "dest");
        Element total = obrigatorio(obrigatorio(inf, "total"), "ICMSTot");

        List<NfeLida.Item> itens = new ArrayList<>();
        for (Element det : filhos(inf, "det")) {
            itens.add(item(det));
        }
        if (itens.isEmpty() || itens.size() > 990
                || itens.stream().map(NfeLida.Item::numeroItem).distinct().count() != itens.size()) {
            throw invalido("Itens inválidos");
        }
        BigDecimal valorProdutos = decimal(total, "vProd");
        itens = ratearTotais(itens, valorProdutos, decimal(total, "vDesc"), decimal(total, "vFrete"),
                decimal(total, "vSeg"), decimal(total, "vOutro"));

        List<NfeLida.Duplicata> duplicatas = new ArrayList<>();
        Element cobr = filho(inf, "cobr");
        if (cobr != null) {
            for (Element dup : filhos(cobr, "dup")) {
                LocalDate vencimento = data(texto(dup, "dVenc"));
                BigDecimal valor = decimal(dup, "vDup");
                if (vencimento != null && valor.signum() > 0) {
                    duplicatas.add(new NfeLida.Duplicata(limpar(texto(dup, "nDup"), 60), vencimento, valor));
                }
            }
        }

        String numero = texto(ide, "nNF");
        if (numero == null || !numero.matches("\\d{1,9}")) {
            throw invalido("Número da nota inválido");
        }
        String dhEmi = texto(ide, "dhEmi");
        return new NfeLida(chave, numero, limpar(texto(ide, "serie"), 3), limpar(texto(ide, "tpAmb"), 1),
                data(dhEmi == null || dhEmi.length() < 10 ? null : dhEmi.substring(0, 10)),
                new NfeLida.Emitente(documentoPessoa(emit), limpar(texto(emit, "xNome"), 150),
                        limpar(texto(emit, "xFant"), 150), limpar(texto(emit, "IE"), 20),
                        limpar(texto(endereco, "xLgr"), 150), limpar(texto(endereco, "nro"), 60),
                        limpar(texto(endereco, "xBairro"), 100), limpar(texto(endereco, "xMun"), 100),
                        limpar(texto(endereco, "cMun"), 7), limpar(texto(endereco, "UF"), 2),
                        limpar(texto(endereco, "CEP"), 8), limpar(texto(endereco, "fone"), 14)),
                documentoPessoa(dest), valorProdutos, decimal(total, "vNF"), itens, duplicatas);
    }

    private NfeLida.Item item(Element det) {
        Element prod = obrigatorio(det, "prod");
        Element imposto = filho(det, "imposto");
        BigDecimal quantidade = decimal(prod, "qCom");
        String codigo = limpar(texto(prod, "cProd"), 60);
        String unidade = limpar(texto(prod, "uCom"), 6);
        String descricao = limpar(texto(prod, "xProd"), 120);
        if (codigo == null || unidade == null || descricao == null || quantidade.signum() <= 0) {
            throw invalido("Item sem código, descrição, unidade ou quantidade");
        }
        List<NfeLida.Lote> lotes = new ArrayList<>();
        for (Element rastro : filhos(prod, "rastro")) {
            String lote = limpar(texto(rastro, "nLote"), 60);
            BigDecimal qLote = decimal(rastro, "qLote");
            if (lote != null && qLote.signum() > 0) {
                lotes.add(new NfeLida.Lote(lote, qLote, data(texto(rastro, "dFab")), data(texto(rastro, "dVal"))));
            }
        }
        String numero = det.getAttribute("nItem");
        if (!numero.matches("\\d{1,3}")) {
            throw invalido("Item sem número");
        }
        return new NfeLida.Item(Integer.parseInt(numero), codigo, gtin(texto(prod, "cEAN")),
                gtin(texto(prod, "cEANTrib")), descricao, limpar(texto(prod, "NCM"), 8), limpar(texto(prod, "CEST"), 7),
                limpar(texto(prod, "CFOP"), 4), unidade, quantidade, decimal(prod, "vUnCom"),
                limpar(texto(prod, "uTrib"), 6), decimal(prod, "qTrib"), decimal(prod, "vProd"), decimal(prod, "vDesc"),
                decimal(prod, "vFrete"), decimal(prod, "vSeg"), decimal(prod, "vOutro"), somar(imposto, "vIPI"),
                somar(imposto, "vII"), somar(imposto, "vICMSST").add(somar(imposto, "vFCPST")), lotes);
    }

    /** Nota que informa frete/seguro/outras/desconto só no total: rateia por valor do produto. */
    private static List<NfeLida.Item> ratearTotais(List<NfeLida.Item> itens, BigDecimal valorProdutos,
            BigDecimal desconto, BigDecimal frete, BigDecimal seguro, BigDecimal outras) {
        BigDecimal[] d = ratear(itens, valorProdutos, desconto, NfeLida.Item::desconto);
        BigDecimal[] f = ratear(itens, valorProdutos, frete, NfeLida.Item::frete);
        BigDecimal[] s = ratear(itens, valorProdutos, seguro, NfeLida.Item::seguro);
        BigDecimal[] o = ratear(itens, valorProdutos, outras, NfeLida.Item::outras);
        List<NfeLida.Item> resultado = new ArrayList<>();
        for (int i = 0; i < itens.size(); i++) {
            NfeLida.Item x = itens.get(i);
            resultado.add(new NfeLida.Item(x.numeroItem(), x.codigoFornecedor(), x.gtin(), x.gtinTributavel(),
                    x.descricao(), x.ncm(), x.cest(), x.cfop(), x.unidade(), x.quantidade(), x.valorUnitario(),
                    x.unidadeTributavel(), x.quantidadeTributavel(), x.valorProduto(), d[i], f[i], s[i], o[i], x.ipi(),
                    x.ii(), x.st(), x.lotes()));
        }
        return resultado;
    }

    private static BigDecimal[] ratear(List<NfeLida.Item> itens, BigDecimal base, BigDecimal total,
            Function<NfeLida.Item, BigDecimal> campo) {
        BigDecimal[] valores = itens.stream().map(campo).toArray(BigDecimal[]::new);
        boolean soNoTotal = total.signum() > 0 && base.signum() > 0
                && Arrays.stream(valores).allMatch(v -> v.signum() == 0);
        if (!soNoTotal) {
            return valores;
        }
        BigDecimal restante = total;
        for (int i = 0; i < valores.length; i++) {
            valores[i] = i == valores.length - 1 ? restante
                    : total.multiply(itens.get(i).valorProduto()).divide(base, 2, RoundingMode.DOWN);
            restante = restante.subtract(valores[i]);
        }
        return valores;
    }

    private static Document documento(byte[] xml) {
        try {
            DocumentBuilderFactory fabrica = DocumentBuilderFactory.newInstance();
            fabrica.setNamespaceAware(true);
            fabrica.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            fabrica.setFeature("http://xml.org/sax/features/external-general-entities", false);
            fabrica.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            fabrica.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            fabrica.setXIncludeAware(false);
            fabrica.setExpandEntityReferences(false);
            DocumentBuilder leitor = fabrica.newDocumentBuilder();
            leitor.setErrorHandler(new DefaultHandler() {
                @Override
                public void fatalError(SAXParseException e) throws SAXException {
                    throw e;
                }
            });
            return leitor.parse(new ByteArrayInputStream(xml));
        } catch (Exception ex) {
            throw invalido("XML malformado ou com construção não permitida");
        }
    }

    static boolean chaveValida(String chave) {
        if (chave == null || !chave.matches("\\d{44}")) {
            return false;
        }
        int soma = 0;
        for (int i = 42, peso = 2; i >= 0; i--, peso = peso == 9 ? 2 : peso + 1) {
            soma += (chave.charAt(i) - '0') * peso;
        }
        int resto = soma % 11;
        return (resto < 2 ? 0 : 11 - resto) == chave.charAt(43) - '0';
    }

    private static String documentoPessoa(Element pessoa) {
        String cnpj = texto(pessoa, "CNPJ");
        String documento = cnpj != null ? cnpj : texto(pessoa, "CPF");
        if (documento == null || !documento.matches("[0-9A-Z]{11,14}")) {
            throw invalido("Emitente ou destinatário sem CNPJ/CPF válido");
        }
        return documento;
    }

    private static String gtin(String valor) {
        return valor != null && valor.matches("\\d{8,14}") ? valor : null;
    }

    private static Element filho(Element pai, String nome) {
        if (pai == null) {
            return null;
        }
        for (Node n = pai.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element e && nome.equals(e.getLocalName())) {
                return e;
            }
        }
        return null;
    }

    private static List<Element> filhos(Element pai, String nome) {
        List<Element> lista = new ArrayList<>();
        for (Node n = pai.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element e && nome.equals(e.getLocalName())) {
                lista.add(e);
            }
        }
        return lista;
    }

    private static Element obrigatorio(Element pai, String nome) {
        Element e = filho(pai, nome);
        if (e == null) {
            throw invalido("Grupo obrigatório ausente: " + nome);
        }
        return e;
    }

    private static String texto(Element pai, String nome) {
        Element e = filho(pai, nome);
        if (e == null) {
            return null;
        }
        String t = e.getTextContent().strip();
        return t.isEmpty() ? null : t;
    }

    private static String limpar(String valor, int maximo) {
        return valor == null || valor.length() <= maximo ? valor : valor.substring(0, maximo);
    }

    private static BigDecimal decimal(Element pai, String nome) {
        return numero(texto(pai, nome));
    }

    private static BigDecimal numero(String t) {
        if (t == null) {
            return BigDecimal.ZERO;
        }
        // formato do leiaute: sem sinal, sem expoente, ponto decimal
        if (!t.matches("\\d{1,11}(\\.\\d{1,10})?")) {
            throw invalido("Valor numérico inválido no XML");
        }
        return new BigDecimal(t);
    }

    /** Soma todas as ocorrências da tag dentro do grupo de impostos do item. */
    private static BigDecimal somar(Element grupo, String nome) {
        BigDecimal soma = BigDecimal.ZERO;
        if (grupo != null) {
            var nos = grupo.getElementsByTagNameNS("*", nome);
            for (int i = 0; i < nos.getLength(); i++) {
                soma = soma.add(numero(nos.item(i).getTextContent().strip()));
            }
        }
        return soma;
    }

    private static LocalDate data(String valor) {
        try {
            return valor == null ? null : LocalDate.parse(valor);
        } catch (DateTimeParseException ex) {
            throw invalido("Data inválida no XML");
        }
    }

    private static BusinessException invalido(String mensagem) {
        return new BusinessException(ComprasErrorCode.NFE_XML_INVALIDO, mensagem);
    }
}
