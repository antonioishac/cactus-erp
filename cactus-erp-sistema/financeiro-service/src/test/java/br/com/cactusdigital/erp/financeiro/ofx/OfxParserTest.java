package br.com.cactusdigital.erp.financeiro.ofx;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class OfxParserTest {

    private static final String OFX = """
            <OFX><BANKTRANLIST>
            <STMTTRN><TRNTYPE>DEBIT<DTPOSTED>20261231<TRNAMT>-3,50<FITID>1<MEMO>TARIFA ação</STMTTRN>
            <STMTTRN><TRNTYPE>CREDIT<DTPOSTED>20261231<TRNAMT>1.234,56<FITID>2<MEMO>PIX</STMTTRN>
            <STMTTRN><TRNTYPE>CREDIT<DTPOSTED>20261231120000[-3:BRT]<TRNAMT>1234.56<FITID>3<MEMO>PIX</STMTTRN>
            </BANKTRANLIST></OFX>""";

    @Test
    void aceitaVirgulaDecimalEAcentosNosDoisEncodings() {
        for (Charset charset : new Charset[] {StandardCharsets.UTF_8, Charset.forName("windows-1252")}) {
            var transacoes = OfxParser.parse(OFX.getBytes(charset)).transacoes();

            assertThat(transacoes).extracting(t -> t.valor())
                    .containsExactly(new BigDecimal("-3.50"), new BigDecimal("1234.56"), new BigDecimal("1234.56"));
            assertThat(transacoes.getFirst().memo()).isEqualTo("TARIFA ação");
        }
    }

    @Test
    void valorIlegivelViraErroDeArquivoENaoErroInterno() {
        assertThatThrownBy(() -> OfxParser.parse(OFX.replace("-3,50", "abc")))
                .isInstanceOf(OfxParseException.class);
    }
}
