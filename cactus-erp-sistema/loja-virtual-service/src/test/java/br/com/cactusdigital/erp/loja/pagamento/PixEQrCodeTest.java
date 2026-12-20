package br.com.cactusdigital.erp.loja.pagamento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.cactusdigital.erp.loja.pagamento.pix.Crc16Ccitt;
import br.com.cactusdigital.erp.loja.pagamento.pix.PixBrCode;
import br.com.cactusdigital.erp.loja.pagamento.qr.QrCode;
import br.com.cactusdigital.erp.loja.pagamento.qr.QrCodeRenderer;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class PixEQrCodeTest {

    @Test
    void crc16VetorConhecido() {
        // vetor padrão do CRC-16/CCITT-FALSE
        assertThat(Crc16Ccitt.hex("123456789".getBytes(StandardCharsets.US_ASCII))).isEqualTo("29B1");
    }

    @Test
    void exemploDoManualDoBancoCentral() {
        String semCrc = "00020126580014br.gov.bcb.pix0136123e4567-e12b-12d1-a456-426655440000"
                + "5204000053039865406100.005802BR5913Fulano de Tal6008BRASILIA62070503***6304";
        String payload = semCrc + Crc16Ccitt.hex(semCrc.getBytes(StandardCharsets.US_ASCII));
        assertThat(PixBrCode.crcValido(payload)).isTrue();
        assertThat(PixBrCode.crcValido(payload.substring(0, payload.length() - 1) + "0")).isFalse();
    }

    @Test
    void geraPayloadComTodosOsCamposObrigatorios() {
        String p = PixBrCode.gerar("9f3b2a60-1c11-4a52-8b0e-5d7c2a1f3e90", "Loja São João", "São Paulo",
                new BigDecimal("123.4"), "CACTUS123abc");
        assertThat(p).startsWith("000201010212").contains("0014br.gov.bcb.pix").contains("5303986").contains("5406123.40")
                .contains("5802BR").contains("5913LOJA SAO JOAO")
                .contains("6009SAO PAULO").contains("0512CACTUS123abc");
        assertThat(PixBrCode.crcValido(p)).isTrue();
        assertThat(p.substring(p.length() - 8, p.length() - 4)).isEqualTo("6304");
    }

    @Test
    void nomeELongosSaoTruncadosEChaveObrigatoria() {
        String p = PixBrCode.gerar("a@b.com", "Um nome de recebedor muito mais longo que vinte e cinco", "Uma cidade enorme demais", null, null);
        assertThat(p).contains("5925UM NOME DE RECEBEDOR MUIT").contains("6015UMA CIDADE ENOR").contains("0503***");
        assertThat(p).doesNotContain("5204000053039865404");
        assertThatThrownBy(() -> PixBrCode.gerar(" ", "L", "C", BigDecimal.ONE, "x")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void qrCodeTemEstruturaValida() {
        String payload = PixBrCode.gerar("9f3b2a60-1c11-4a52-8b0e-5d7c2a1f3e90", "Loja Teste", "Sao Paulo", new BigDecimal("50.00"),
                "CACTUS1abc");
        QrCode qr = QrCode.codificar(payload);
        assertThat(qr.versao()).isBetween(5, 10);
        assertThat(qr.tamanho()).isEqualTo(qr.versao() * 4 + 17);
        // os três localizadores: canto 7x7 com anel escuro, miolo 3x3 escuro
        for (int[] c : new int[][] {{0, 0}, {qr.tamanho() - 7, 0}, {0, qr.tamanho() - 7}}) {
            assertThat(qr.escuro(c[0], c[1])).isTrue();
            assertThat(qr.escuro(c[0] + 1, c[1] + 1)).isFalse();
            assertThat(qr.escuro(c[0] + 3, c[1] + 3)).isTrue();
        }
        assertThat(qr.escuro(8, qr.tamanho() - 8)).as("módulo escuro fixo").isTrue();
        String svg = QrCodeRenderer.svg(qr);
        assertThat(svg).startsWith("<svg").contains("viewBox=\"0 0 " + (qr.tamanho() + 8));
        byte[] png = QrCodeRenderer.png(qr, 4);
        assertThat(png).startsWith(new byte[] {(byte) 0x89, 'P', 'N', 'G'});
    }

    @Test
    void versaoCresceComOTextoETextoGrandeDemaisFalha() {
        assertThat(QrCode.codificar("oi").versao()).isEqualTo(1);
        assertThat(QrCode.codificar("x".repeat(100)).versao()).isGreaterThan(QrCode.codificar("x".repeat(10)).versao());
        assertThatThrownBy(() -> QrCode.codificar("x".repeat(400))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void mesmoTextoGeraSempreOMesmoQr() {
        String svg1 = QrCodeRenderer.svg(QrCode.codificar("determinístico"));
        String svg2 = QrCodeRenderer.svg(QrCode.codificar("determinístico"));
        assertThat(svg1).isEqualTo(svg2);
    }
}
