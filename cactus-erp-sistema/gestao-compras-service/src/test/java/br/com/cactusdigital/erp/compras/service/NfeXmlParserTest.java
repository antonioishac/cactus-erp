package br.com.cactusdigital.erp.compras.service;

import static br.com.cactusdigital.erp.compras.service.NfeSintetica.bytes;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import org.junit.jupiter.api.Test;

class NfeXmlParserTest {

    private final NfeXmlParser parser = new NfeXmlParser();

    @Test
    void leItensLotesDuplicatasERateiaFreteDoTotal() {
        NfeLida nfe = parser.ler(bytes(NfeSintetica.xml(1)));

        assertThat(nfe.chaveAcesso()).isEqualTo(NfeSintetica.chave(1));
        assertThat(nfe.emitente().documento()).isEqualTo(NfeSintetica.CNPJ_EMITENTE);
        assertThat(nfe.duplicatas()).hasSize(2);
        NfeLida.Item caixa = nfe.itens().getFirst();
        assertThat(caixa.gtin()).isNull();
        assertThat(caixa.lotes()).extracting(NfeLida.Lote::codigo).containsExactly("L1", "L2");
        assertThat(caixa.ipi()).isEqualByComparingTo("4.00");
        assertThat(caixa.frete()).isEqualByComparingTo("8.33");
        assertThat(nfe.itens().getLast().frete()).isEqualByComparingTo("1.67");
    }

    @Test
    void recusaDoctypeEntidadeExternaEBomba() {
        String xxe = "<?xml version=\"1.0\"?><!DOCTYPE nfeProc [<!ENTITY x SYSTEM \"file:///etc/passwd\">]>"
                + "<nfeProc>&x;</nfeProc>";
        String bomba = "<?xml version=\"1.0\"?><!DOCTYPE n [<!ENTITY a \"aaaaaaaaaa\"><!ENTITY b \"&a;&a;&a;&a;&a;\">]>"
                + "<nfeProc>&b;</nfeProc>";
        for (String xml : new String[] {xxe, bomba}) {
            assertThatThrownBy(() -> parser.ler(bytes(xml))).isInstanceOf(BusinessException.class)
                    .hasMessageContaining("não permitida");
        }
    }

    @Test
    void recusaNotaCanceladaChaveAdulteradaValorInvalidoEArquivoGrande() {
        String xml = NfeSintetica.xml(2);
        assertThatThrownBy(() -> parser.ler(bytes(xml.replace("<cStat>100</cStat>", "<cStat>101</cStat>"))))
                .hasMessageContaining("não está autorizada");
        assertThatThrownBy(() -> parser.ler(bytes(
                xml.replace("<chNFe>" + NfeSintetica.chave(2), "<chNFe>" + NfeSintetica.chave(3)))))
                .hasMessageContaining("Chave de acesso");
        assertThatThrownBy(() -> parser.ler(bytes(xml.replace("<qCom>5.0000</qCom>", "<qCom>1e999999999</qCom>"))))
                .hasMessageContaining("numérico");
        assertThatThrownBy(() -> parser.ler(new byte[NfeXmlParser.TAMANHO_MAXIMO + 1])).hasMessageContaining("2 MB");
        assertThatThrownBy(() -> parser.ler(bytes("<resNFe/>"))).hasMessageContaining("resumo");
    }

    @org.junit.jupiter.api.Test
    void codigoDeEmbalagemDoCadastroTrazOFator() {
        var produto = new br.com.cactusdigital.erp.compras.client.CadastroClient.Produto(1L, "Refri", "7891",
                java.util.List.of(new br.com.cactusdigital.erp.compras.client.CadastroClient.CodigoBarras(
                        "17891", new java.math.BigDecimal("12"))));

        org.assertj.core.api.Assertions.assertThat(produto.fatorDoCodigo("7891")).contains(java.math.BigDecimal.ONE);
        org.assertj.core.api.Assertions.assertThat(produto.fatorDoCodigo("17891")).contains(new java.math.BigDecimal("12"));
        org.assertj.core.api.Assertions.assertThat(produto.fatorDoCodigo("0")).isEmpty();
    }
}
