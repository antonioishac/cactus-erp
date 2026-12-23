package br.com.cactusdigital.erp.fiscal.sefaz;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.fiscal.entity.SituacaoNfeRecebida;
import br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode;
import java.io.StringReader;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

/**
 * Lê o XML de um documento da distribuição DF-e (resNFe, nfeProc, resEvento, procEventoNFe). Parser sem DTD nem
 * entidades externas (o XML vem de terceiros). Raiz desconhecida devolve {@code null}: o documento é ignorado pelo
 * chamador, sem derrubar o lote.
 */
@Component
public class InterpretadorDocumentoDfe {

    public DocumentoDfeInterpretado interpretar(String xml) {
        Element raiz = parse(xml).getDocumentElement();
        return switch (raiz.getLocalName()) {
            case "resNFe" -> resumoNfe(raiz);
            case "nfeProc" -> nfeCompleta(raiz);
            case "resEvento" -> resumoEvento(raiz);
            case "procEventoNFe" -> eventoCompleto(raiz);
            default -> null;
        };
    }

    private DocumentoDfeInterpretado resumoNfe(Element raiz) {
        return new DocumentoDfeInterpretado(DocumentoDfeInterpretado.Natureza.RESUMO_NFE,
                texto(raiz, "chNFe"), primeiro(texto(raiz, "CNPJ"), texto(raiz, "CPF")), texto(raiz, "xNome"), texto(raiz, "IE"),
                instante(texto(raiz, "dhEmi")), decimal(texto(raiz, "vNF")), SituacaoNfeRecebida.deCodigo(texto(raiz, "cSitNFe")),
                texto(raiz, "nProt"), null, null, null, null);
    }

    private DocumentoDfeInterpretado nfeCompleta(Element raiz) {
        Element infNfe = elemento(raiz, "infNFe");
        Element emit = elemento(infNfe, "emit");
        Element protocolo = elemento(raiz, "infProt");
        String chave = texto(protocolo, "chNFe");
        if (chave == null && infNfe != null && infNfe.getAttribute("Id").startsWith("NFe")) {
            chave = infNfe.getAttribute("Id").substring(3);
        }
        String codigoStatus = texto(protocolo, "cStat");
        return new DocumentoDfeInterpretado(DocumentoDfeInterpretado.Natureza.NFE_COMPLETA,
                chave, primeiro(texto(emit, "CNPJ"), texto(emit, "CPF")), texto(emit, "xNome"), texto(emit, "IE"),
                instante(texto(elemento(infNfe, "ide"), "dhEmi")), decimal(texto(elemento(infNfe, "ICMSTot"), "vNF")),
                situacaoPeloStatus(codigoStatus), texto(protocolo, "nProt"), null, null, null, null);
    }

    private DocumentoDfeInterpretado resumoEvento(Element raiz) {
        return new DocumentoDfeInterpretado(DocumentoDfeInterpretado.Natureza.RESUMO_EVENTO,
                texto(raiz, "chNFe"), null, null, null, null, null, null, texto(raiz, "nProt"),
                texto(raiz, "tpEvento"), sequencia(texto(raiz, "nSeqEvento")), texto(raiz, "xEvento"), instante(texto(raiz, "dhEvento")));
    }

    private DocumentoDfeInterpretado eventoCompleto(Element raiz) {
        Element infEvento = elemento(elemento(raiz, "evento"), "infEvento");
        Element retorno = elemento(raiz, "retEvento");
        return new DocumentoDfeInterpretado(DocumentoDfeInterpretado.Natureza.EVENTO_COMPLETO,
                texto(infEvento, "chNFe"), null, null, null, null, null, null, texto(retorno, "nProt"),
                texto(infEvento, "tpEvento"), sequencia(texto(infEvento, "nSeqEvento")), texto(infEvento, "descEvento"),
                instante(texto(infEvento, "dhEvento")));
    }

    /** 100/150 autorizada (uso autorizado), 110/301/302 denegada. */
    private static SituacaoNfeRecebida situacaoPeloStatus(String codigoStatus) {
        if (codigoStatus == null) {
            return null;
        }
        return switch (codigoStatus) {
            case "100", "150" -> SituacaoNfeRecebida.AUTORIZADA;
            case "110", "301", "302" -> SituacaoNfeRecebida.DENEGADA;
            default -> null;
        };
    }

    private static Document parse(String xml) {
        try {
            DocumentBuilderFactory fabrica = DocumentBuilderFactory.newInstance();
            fabrica.setNamespaceAware(true);
            fabrica.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            fabrica.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            fabrica.setXIncludeAware(false);
            fabrica.setExpandEntityReferences(false);
            return fabrica.newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
        } catch (Exception ex) {
            throw new BusinessException(FiscalErrorCode.DFE_DOCUMENTO_INVALIDO, "XML da distribuição DF-e ilegível: " + ex.getMessage());
        }
    }

    /** Primeiro descendente (ou o próprio) com este nome local. */
    private static Element elemento(Element escopo, String nome) {
        if (escopo == null) {
            return null;
        }
        if (nome.equals(escopo.getLocalName())) {
            return escopo;
        }
        NodeList achados = escopo.getElementsByTagNameNS("*", nome);
        return achados.getLength() == 0 ? null : (Element) achados.item(0);
    }

    private static String texto(Element escopo, String nome) {
        if (escopo == null) {
            return null;
        }
        NodeList achados = escopo.getElementsByTagNameNS("*", nome);
        if (achados.getLength() == 0) {
            return null;
        }
        Node no = achados.item(0);
        String valor = no.getTextContent();
        return valor == null || valor.isBlank() ? null : valor.trim();
    }

    private static String primeiro(String a, String b) {
        return a != null ? a : b;
    }

    private static Instant instante(String valor) {
        if (valor == null) {
            return null;
        }
        try {
            return OffsetDateTime.parse(valor).toInstant();
        } catch (DateTimeParseException ex) {
            return null;
        }
    }

    private static BigDecimal decimal(String valor) {
        try {
            return valor == null ? null : new BigDecimal(valor);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static Short sequencia(String valor) {
        try {
            return valor == null ? null : Short.valueOf(valor);
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
