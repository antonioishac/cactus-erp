package br.com.cactusdigital.erp.fiscal.sefaz;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.fiscal.entity.SituacaoNfeRecebida;
import br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;

/** XMLs de exemplo montados à mão a partir do leiaute (resNFe 1.01, nfeProc 4.00, resEvento 1.01, procEventoNFe 1.00), dados fictícios. */
public class InterpretadorDocumentoDfeTest {

    public static final String CHAVE = "35261011222333000181550010000000101234567890";

    public static final String RES_NFE = """
            <resNFe xmlns="http://www.portalfiscal.inf.br/nfe" versao="1.01">
              <chNFe>35261011222333000181550010000000101234567890</chNFe><CNPJ>11222333000181</CNPJ><xNome>FORNECEDOR FICTICIO LTDA</xNome><IE>123456789012</IE>
              <dhEmi>2026-12-20T10:30:00-03:00</dhEmi><tpNF>1</tpNF><vNF>1234.56</vNF><digVal>abc=</digVal>
              <dhRecbto>2026-12-20T10:31:00-03:00</dhRecbto><nProt>135260000000001</nProt><cSitNFe>1</cSitNFe>
            </resNFe>""";

    public static final String NFE_PROC = """
            <nfeProc xmlns="http://www.portalfiscal.inf.br/nfe" versao="4.00">
              <NFe><infNFe Id="NFe35261011222333000181550010000000101234567890" versao="4.00">
                <ide><cUF>35</cUF><dhEmi>2026-12-20T10:30:00-03:00</dhEmi></ide>
                <emit><CNPJ>11222333000181</CNPJ><xNome>FORNECEDOR FICTICIO LTDA</xNome><IE>123456789012</IE></emit>
                <dest><CNPJ>99888777000166</CNPJ><xNome>NF-E EMITIDA EM AMBIENTE DE HOMOLOGACAO - SEM VALOR FISCAL</xNome></dest>
                <total><ICMSTot><vNF>1234.56</vNF></ICMSTot></total>
              </infNFe></NFe>
              <protNFe versao="4.00"><infProt><tpAmb>2</tpAmb><chNFe>35261011222333000181550010000000101234567890</chNFe><nProt>135260000000001</nProt><cStat>100</cStat></infProt></protNFe>
            </nfeProc>""";

    public static final String RES_EVENTO = """
            <resEvento xmlns="http://www.portalfiscal.inf.br/nfe" versao="1.01">
              <cOrgao>91</cOrgao><CNPJ>11222333000181</CNPJ><chNFe>35261011222333000181550010000000101234567890</chNFe><dhEvento>2026-12-21T09:00:00-03:00</dhEvento>
              <tpEvento>110111</tpEvento><nSeqEvento>1</nSeqEvento><xEvento>Cancelamento registrado</xEvento>
              <dhRecbto>2026-12-21T09:00:05-03:00</dhRecbto><nProt>891260000000009</nProt>
            </resEvento>""";

    public static final String PROC_EVENTO = """
            <procEventoNFe xmlns="http://www.portalfiscal.inf.br/nfe" versao="1.00">
              <evento versao="1.00"><infEvento Id="ID21021013526101122233300018155001000000010123456789001"><cOrgao>91</cOrgao><tpAmb>2</tpAmb><CNPJ>99888777000166</CNPJ>
                <chNFe>35261011222333000181550010000000101234567890</chNFe><dhEvento>2026-12-21T11:00:00-03:00</dhEvento><tpEvento>210210</tpEvento><nSeqEvento>1</nSeqEvento>
                <verEvento>1.00</verEvento><detEvento versao="1.00"><descEvento>Ciencia da Operacao</descEvento></detEvento></infEvento></evento>
              <retEvento versao="1.00"><infEvento><tpAmb>2</tpAmb><cStat>135</cStat><chNFe>35261011222333000181550010000000101234567890</chNFe><nProt>891260000000010</nProt></infEvento></retEvento>
            </procEventoNFe>""";

    private final InterpretadorDocumentoDfe interpretador = new InterpretadorDocumentoDfe();

    @Test
    void resumoDaNfe() {
        var lido = interpretador.interpretar(RES_NFE);

        assertThat(lido.natureza()).isEqualTo(DocumentoDfeInterpretado.Natureza.RESUMO_NFE);
        assertThat(lido.chaveAcesso()).isEqualTo(CHAVE);
        assertThat(lido.cnpjEmitente()).isEqualTo("11222333000181");
        assertThat(lido.nomeEmitente()).isEqualTo("FORNECEDOR FICTICIO LTDA");
        assertThat(lido.valorTotal()).isEqualByComparingTo(new BigDecimal("1234.56"));
        assertThat(lido.situacaoNfe()).isEqualTo(SituacaoNfeRecebida.AUTORIZADA);
        assertThat(lido.protocolo()).isEqualTo("135260000000001");
        assertThat(lido.dataEmissao()).isEqualTo(Instant.parse("2026-12-20T13:30:00Z"));
    }

    @Test
    void nfeCompletaTomaOEmitenteENaoODestinatario() {
        var lido = interpretador.interpretar(NFE_PROC);

        assertThat(lido.natureza()).isEqualTo(DocumentoDfeInterpretado.Natureza.NFE_COMPLETA);
        assertThat(lido.chaveAcesso()).isEqualTo(CHAVE);
        assertThat(lido.cnpjEmitente()).isEqualTo("11222333000181");
        assertThat(lido.valorTotal()).isEqualByComparingTo("1234.56");
        assertThat(lido.situacaoNfe()).isEqualTo(SituacaoNfeRecebida.AUTORIZADA);
        assertThat(lido.protocolo()).isEqualTo("135260000000001");
    }

    @Test
    void resumoDeEvento() {
        var lido = interpretador.interpretar(RES_EVENTO);

        assertThat(lido.natureza()).isEqualTo(DocumentoDfeInterpretado.Natureza.RESUMO_EVENTO);
        assertThat(lido.tipoEvento()).isEqualTo("110111");
        assertThat(lido.sequenciaEvento()).isEqualTo((short) 1);
        assertThat(lido.descricaoEvento()).isEqualTo("Cancelamento registrado");
        assertThat(lido.protocolo()).isEqualTo("891260000000009");
    }

    @Test
    void eventoCompletoUsaOEventoEOProtocoloDoRetorno() {
        var lido = interpretador.interpretar(PROC_EVENTO);

        assertThat(lido.natureza()).isEqualTo(DocumentoDfeInterpretado.Natureza.EVENTO_COMPLETO);
        assertThat(lido.chaveAcesso()).isEqualTo(CHAVE);
        assertThat(lido.tipoEvento()).isEqualTo("210210");
        assertThat(lido.descricaoEvento()).isEqualTo("Ciencia da Operacao");
        assertThat(lido.protocolo()).isEqualTo("891260000000010");
    }

    @Test
    void raizDesconhecidaEhIgnorada() {
        assertThat(interpretador.interpretar("<resOutraCoisa xmlns=\"http://www.portalfiscal.inf.br/nfe\"/>")).isNull();
    }

    @Test
    void xmlIlegivelOuComDoctypeEhRecusado() {
        assertThatThrownBy(() -> interpretador.interpretar("<resNFe>")).isInstanceOfSatisfying(BusinessException.class,
                e -> assertThat(e.getErrorCode()).isEqualTo(FiscalErrorCode.DFE_DOCUMENTO_INVALIDO));
        assertThatThrownBy(() -> interpretador.interpretar("<!DOCTYPE x [<!ENTITY e SYSTEM \"file:///etc/passwd\">]><resNFe>&e;</resNFe>"))
                .isInstanceOf(BusinessException.class);
    }
}
