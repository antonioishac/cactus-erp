package br.com.cactusdigital.erp.loja.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class ProcessadorImagemTest {

    private static byte[] imagem(String formato, int largura, int altura) throws IOException {
        BufferedImage img = new BufferedImage(largura, altura,
                formato.equals("png") ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.RED);
        g.fillRect(0, 0, largura / 2, altura);
        g.dispose();
        ByteArrayOutputStream saida = new ByteArrayOutputStream();
        ImageIO.write(img, formato, saida);
        return saida.toByteArray();
    }

    private static BufferedImage abrir(byte[] bytes) throws IOException {
        return ImageIO.read(new ByteArrayInputStream(bytes));
    }

    /** Insere um APP1 EXIF com a orientação logo após o SOI. */
    private static byte[] comOrientacao(byte[] jpeg, int orientacao) {
        ByteBuffer app1 = ByteBuffer.allocate(36);
        app1.putShort((short) 0xFFE1).putShort((short) 34).putInt(0x45786966).putShort((short) 0);
        app1.putShort((short) 0x4D4D).putShort((short) 42).putInt(8).putShort((short) 1);
        app1.putShort((short) 0x0112).putShort((short) 3).putInt(1).putShort((short) orientacao).putShort((short) 0);
        app1.putInt(0);
        return ByteBuffer.allocate(jpeg.length + 36).put(jpeg, 0, 2).put(app1.array()).put(jpeg, 2, jpeg.length - 2).array();
    }

    @Test
    void reduzAoLadoMaximoMantendoProporcao() throws IOException {
        BufferedImage saida = abrir(ProcessadorImagem.processar(imagem("jpg", 3200, 2000), "image/jpeg"));
        assertThat(saida.getWidth()).isEqualTo(1600);
        assertThat(saida.getHeight()).isEqualTo(1000);
    }

    @Test
    void naoAmpliaImagemPequenaEPreservaTransparencia() throws IOException {
        BufferedImage saida = abrir(ProcessadorImagem.processar(imagem("png", 40, 20), "image/png"));
        assertThat(saida.getWidth()).isEqualTo(40);
        assertThat(saida.getRGB(39, 0) >>> 24).isZero();
    }

    @Test
    void aplicaARotacaoDoExifEDescartaOsMetadados() throws IOException {
        byte[] foto = comOrientacao(imagem("jpg", 80, 40), 6);
        assertThat(ProcessadorImagem.orientacao(foto)).isEqualTo(6);

        byte[] processada = ProcessadorImagem.processar(foto, "image/jpeg");

        BufferedImage saida = abrir(processada);
        assertThat(saida.getWidth()).isEqualTo(40);
        assertThat(saida.getHeight()).isEqualTo(80);
        // a metade vermelha, que estava à esquerda, passa para cima
        assertThat(new Color(saida.getRGB(20, 10)).getRed()).isGreaterThan(200);
        assertThat(new Color(saida.getRGB(20, 70)).getRed()).isLessThan(60);
        assertThat(ProcessadorImagem.orientacao(processada)).isEqualTo(1);
    }

    @Test
    void recusaArquivoCorrompidoEImagemComPixelsDemais() throws IOException {
        byte[] quebrado = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 1, 2, 3};
        assertThatThrownBy(() -> ProcessadorImagem.processar(quebrado, "image/jpeg")).isInstanceOf(BusinessException.class);

        byte[] bomba = imagem("png", 10, 10);
        ByteBuffer.wrap(bomba).putInt(16, 20_000).putInt(20, 20_000); // largura e altura no cabeçalho IHDR
        assertThatThrownBy(() -> ProcessadorImagem.processar(bomba, "image/png")).isInstanceOf(BusinessException.class);
    }

    private static byte[] bloco(String tipo, byte[] dados) {
        ByteBuffer b = ByteBuffer.allocate(8 + dados.length + (dados.length & 1)).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        b.put(tipo.getBytes(java.nio.charset.StandardCharsets.US_ASCII)).putInt(dados.length).put(dados);
        return b.array();
    }

    private static byte[] webp(byte[]... blocos) {
        ByteArrayOutputStream corpo = new ByteArrayOutputStream();
        corpo.writeBytes("WEBP".getBytes());
        for (byte[] b : blocos) {
            corpo.writeBytes(b);
        }
        ByteBuffer cab = ByteBuffer.allocate(8).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        cab.put("RIFF".getBytes()).putInt(corpo.size());
        ByteArrayOutputStream tudo = new ByteArrayOutputStream();
        tudo.writeBytes(cab.array());
        tudo.writeBytes(corpo.toByteArray());
        return tudo.toByteArray();
    }

    @Test
    void webpPerdeExifEXmpMasMantemOsDadosDaImagem() {
        byte[] vp8x = new byte[10];
        vp8x[0] = 0x08 | 0x04 | 0x10; // EXIF + XMP + alfa
        byte[] imagem = new byte[] {1, 2, 3, 4, 5};
        byte[] original = webp(bloco("VP8X", vp8x), bloco("VP8 ", imagem), bloco("EXIF", "GPS-latitude-secreta".getBytes()),
                bloco("XMP ", "<x:xmpmeta/>".getBytes()));
        byte[] limpo = ProcessadorImagem.processar(original, "image/webp");
        String texto = new String(limpo, java.nio.charset.StandardCharsets.ISO_8859_1);
        assertThat(texto).doesNotContain("EXIF").doesNotContain("XMP ").doesNotContain("GPS").contains("VP8 ");
        assertThat(ByteBuffer.wrap(limpo).order(java.nio.ByteOrder.LITTLE_ENDIAN).getInt(4)).isEqualTo(limpo.length - 8);
        assertThat(limpo[20] & 0x0C).isZero(); // bits de EXIF/XMP do VP8X apagados
        assertThat(limpo[20] & 0x10).isEqualTo(0x10); // alfa preservado
    }

    @Test
    void webpMalformadoEhRecusado() {
        assertThatThrownBy(() -> ProcessadorImagem.processar("RIFFxxxxWAVE".getBytes(), "image/webp")).isInstanceOf(BusinessException.class);
        byte[] truncado = webp(bloco("VP8 ", new byte[40]));
        byte[] cortado = java.util.Arrays.copyOf(truncado, truncado.length - 20);
        assertThatThrownBy(() -> ProcessadorImagem.processar(cortado, "image/webp")).isInstanceOf(BusinessException.class);
    }
}
