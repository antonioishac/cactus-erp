package br.com.cactusdigital.erp.fiscal.service;

import java.io.StringReader;
import java.math.BigDecimal;
import javax.xml.parsers.DocumentBuilderFactory;
import lombok.extern.slf4j.Slf4j;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

/**
 * Destino e peso como saíram no {@code nfeProc} autorizado: o manifesto não pode divergir da nota, mesmo que o cadastro
 * do cliente tenha mudado depois. Campo ausente vem {@code null}.
 */
@Slf4j
record DestinoNfeXml(Integer codigoIbgeMunicipio, String municipio, String uf, String cep, BigDecimal pesoBruto) {

    static final DestinoNfeXml VAZIO = new DestinoNfeXml(null, null, null, null, null);

    static DestinoNfeXml ler(String xml) {
        if (xml == null || xml.isBlank()) {
            return VAZIO;
        }
        try {
            DocumentBuilderFactory fabrica = DocumentBuilderFactory.newInstance();
            fabrica.setNamespaceAware(true);
            fabrica.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            Element raiz = fabrica.newDocumentBuilder().parse(new InputSource(new StringReader(xml))).getDocumentElement();
            Element endereco = primeiro(raiz, "enderDest");
            String ibge = texto(endereco, "cMun");
            BigDecimal peso = null;
            NodeList volumes = raiz.getElementsByTagNameNS("*", "vol");
            for (int i = 0; i < volumes.getLength(); i++) {
                String pesoB = texto((Element) volumes.item(i), "pesoB");
                if (pesoB != null) {
                    peso = (peso == null ? BigDecimal.ZERO : peso).add(new BigDecimal(pesoB));
                }
            }
            return new DestinoNfeXml(ibge == null ? null : Integer.valueOf(ibge), texto(endereco, "xMun"),
                    texto(endereco, "UF"), texto(endereco, "CEP"), peso);
        } catch (Exception ex) {
            log.warn("nfeProc ilegível para o MDF-e: {}", ex.getMessage());
            return VAZIO;
        }
    }

    private static Element primeiro(Element pai, String nome) {
        NodeList nos = pai == null ? null : pai.getElementsByTagNameNS("*", nome);
        return nos == null || nos.getLength() == 0 ? null : (Element) nos.item(0);
    }

    private static String texto(Element pai, String nome) {
        Element no = primeiro(pai, nome);
        return no == null ? null : no.getTextContent();
    }
}
