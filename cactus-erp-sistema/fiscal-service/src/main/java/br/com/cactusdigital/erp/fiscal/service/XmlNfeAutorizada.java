package br.com.cactusdigital.erp.fiscal.service;

import br.com.cactusdigital.erp.fiscal.entity.DuplicataNfe;
import java.io.StringReader;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.xml.parsers.DocumentBuilderFactory;
import lombok.extern.slf4j.Slf4j;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

/**
 * O que o DANFE copia do {@code nfeProc}: o documento auxiliar não pode divergir do XML autorizado. Campo ausente vem
 * {@code null} (ou coleção vazia).
 */
@Slf4j
record XmlNfeAutorizada(String nomeDestinatario, String modalidadeFrete, String informacoesComplementares,
                        OffsetDateTime dataAutorizacao, Map<Integer, String> origemPorItem, List<DuplicataNfe> duplicatas) {

    static final XmlNfeAutorizada VAZIO = new XmlNfeAutorizada(null, null, null, null, Map.of(), List.of());

    static XmlNfeAutorizada ler(String xml) {
        if (xml == null || xml.isBlank()) {
            return VAZIO;
        }
        try {
            DocumentBuilderFactory fabrica = DocumentBuilderFactory.newInstance();
            fabrica.setNamespaceAware(true);
            fabrica.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            Document doc = fabrica.newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
            Element raiz = doc.getDocumentElement();

            Map<Integer, String> origens = new HashMap<>();
            for (Element det : elementos(raiz, "det")) {
                String origem = texto(det, "orig");
                if (origem != null) {
                    origens.put(Integer.valueOf(det.getAttribute("nItem")), origem);
                }
            }
            List<DuplicataNfe> duplicatas = elementos(raiz, "dup").stream()
                    .map(dup -> new DuplicataNfe(texto(dup, "nDup"),
                            texto(dup, "dVenc") == null ? null : LocalDate.parse(texto(dup, "dVenc")),
                            new BigDecimal(texto(dup, "vDup"))))
                    .toList();
            String recebimento = dentroDe(raiz, "infProt", "dhRecbto");
            return new XmlNfeAutorizada(dentroDe(raiz, "dest", "xNome"), dentroDe(raiz, "transp", "modFrete"),
                    dentroDe(raiz, "infAdic", "infCpl"), recebimento == null ? null : OffsetDateTime.parse(recebimento),
                    origens, duplicatas);
        } catch (Exception ex) {
            log.warn("nfeProc ilegível, DANFE montado sem ele: {}", ex.getMessage());
            return VAZIO;
        }
    }

    private static List<Element> elementos(Element pai, String nome) {
        NodeList nos = pai.getElementsByTagNameNS("*", nome);
        List<Element> elementos = new ArrayList<>(nos.getLength());
        for (int i = 0; i < nos.getLength(); i++) {
            elementos.add((Element) nos.item(i));
        }
        return elementos;
    }

    private static String texto(Element pai, String nome) {
        List<Element> encontrados = elementos(pai, nome);
        return encontrados.isEmpty() ? null : encontrados.get(0).getTextContent();
    }

    private static String dentroDe(Element raiz, String grupo, String nome) {
        List<Element> grupos = elementos(raiz, grupo);
        return grupos.isEmpty() ? null : texto(grupos.get(0), nome);
    }
}
