package br.com.cactusdigital.erp.compras.service;

import java.nio.charset.StandardCharsets;

/** XML sintético de NF-e para testes: documentos, nomes e valores inventados. */
public final class NfeSintetica {

    public static final String CNPJ_EMITENTE = "11111111000191";
    public static final String CNPJ_EMPRESA = "22222222000191";

    private NfeSintetica() {
    }

    public static String chave(int numero) {
        String base = "3526121111111100019155001" + String.format("%09d", numero) + "1" + String.format("%08d", numero);
        int soma = 0;
        for (int i = base.length() - 1, peso = 2; i >= 0; i--, peso = peso == 9 ? 2 : peso + 1) {
            soma += (base.charAt(i) - '0') * peso;
        }
        int resto = soma % 11;
        return base + (resto < 2 ? 0 : 11 - resto);
    }

    /** 2 itens: caixa (2 CX, rastro em 2 lotes, IPI 4,00 e frete só no total) e unidade avulsa; total 134,00. */
    public static String xml(int numero) {
        String chave = chave(numero);
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <nfeProc xmlns="http://www.portalfiscal.inf.br/nfe" versao="4.00"><NFe><infNFe Id="NFe%s" versao="4.00">
                <ide><mod>55</mod><serie>1</serie><nNF>%d</nNF><dhEmi>2026-12-20T10:00:00-03:00</dhEmi><tpAmb>2</tpAmb></ide>
                <emit><CNPJ>%s</CNPJ><xNome>Fornecedor Ficticio Ltda</xNome><enderEmit><xLgr>Rua A</xLgr><nro>1</nro>
                <xMun>Cidade</xMun><UF>SP</UF></enderEmit></emit>
                <dest><CNPJ>%s</CNPJ></dest>
                <det nItem="1"><prod><cProd>FX-1</cProd><cEAN>SEM GTIN</cEAN><xProd>Produto em caixa</xProd><NCM>22021000</NCM>
                <uCom>CX</uCom><qCom>2.0000</qCom><vUnCom>50.0000000000</vUnCom><vProd>100.00</vProd><cEANTrib>7890000000017</cEANTrib>
                <uTrib>UN</uTrib><qTrib>24.0000</qTrib>
                <rastro><nLote>L1</nLote><qLote>1.000</qLote><dFab>2026-11-01</dFab><dVal>2027-11-01</dVal></rastro>
                <rastro><nLote>L2</nLote><qLote>1.000</qLote><dFab>2026-11-02</dFab><dVal>2027-11-02</dVal></rastro></prod>
                <imposto><IPI><IPITrib><vIPI>4.00</vIPI></IPITrib></IPI></imposto></det>
                <det nItem="2"><prod><cProd>FX-2</cProd><cEAN>7890000000024</cEAN><xProd>Produto avulso</xProd>
                <uCom>UN</uCom><qCom>5.0000</qCom><vUnCom>4.0000000000</vUnCom><vProd>20.00</vProd><cEANTrib>7890000000024</cEANTrib>
                <uTrib>UN</uTrib><qTrib>5.0000</qTrib></prod><imposto/></det>
                <total><ICMSTot><vProd>120.00</vProd><vDesc>0.00</vDesc><vFrete>10.00</vFrete><vNF>134.00</vNF></ICMSTot></total>
                <cobr><dup><nDup>001</nDup><dVenc>2027-01-20</dVenc><vDup>67.00</vDup></dup>
                <dup><nDup>002</nDup><dVenc>2027-02-20</dVenc><vDup>67.00</vDup></dup></cobr>
                </infNFe></NFe><protNFe><infProt><chNFe>%s</chNFe><cStat>100</cStat></infProt></protNFe></nfeProc>
                """.formatted(chave, numero, CNPJ_EMITENTE, CNPJ_EMPRESA, chave);
    }

    public static byte[] bytes(String xml) {
        return xml.getBytes(StandardCharsets.UTF_8);
    }
}
