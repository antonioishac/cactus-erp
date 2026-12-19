package br.com.cactusdigital.erp.agentes.imagem;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class TratadorImagemTest {

    private final TratadorImagem tratador = new TratadorImagem();

    private static byte[] png(BufferedImage img) throws Exception {
        ByteArrayOutputStream saida = new ByteArrayOutputStream();
        ImageIO.write(img, "png", saida);
        return saida.toByteArray();
    }

    /** Produto vermelho num fundo cinza claro liso, deslocado para um canto, em foto retangular. */
    private static BufferedImage fotoComFundoCinza() {
        BufferedImage img = new BufferedImage(500, 400, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(new Color(228, 228, 228));
        g.fillRect(0, 0, 500, 400);
        g.setColor(new Color(200, 20, 20));
        g.fillRect(60, 40, 140, 220);
        g.dispose();
        return img;
    }

    @Test
    void geraQuadradoBrancoComOProdutoCentralizadoEFundoLimpo() throws Exception {
        var tratada = tratador.tratar(png(fotoComFundoCinza()), 600).orElseThrow();

        BufferedImage saida = ImageIO.read(new ByteArrayInputStream(tratada.jpeg()));
        assertThat(saida.getWidth()).isEqualTo(600);
        assertThat(saida.getHeight()).isEqualTo(600);
        assertThat(tratada.fundoLimpo()).isTrue();
        assertThat(tratada.larguraOriginal()).isEqualTo(500);
        assertThat(tratada.sha256()).hasSize(64);
        // cantos viram branco (o cinza foi limpo) e o centro é o produto vermelho
        for (int[] canto : new int[][] {{3, 3}, {596, 3}, {3, 596}, {596, 596}}) {
            Color cor = new Color(saida.getRGB(canto[0], canto[1]));
            assertThat(cor.getRed()).isGreaterThan(245);
            assertThat(cor.getGreen()).isGreaterThan(245);
            assertThat(cor.getBlue()).isGreaterThan(245);
        }
        Color centro = new Color(saida.getRGB(300, 300));
        assertThat(centro.getRed()).isGreaterThan(150);
        assertThat(centro.getGreen()).isLessThan(80);
    }

    @Test
    void naoMexeNoFundoQuandoABordaNaoELisa() throws Exception {
        BufferedImage img = new BufferedImage(300, 300, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 300; y++) {
            for (int x = 0; x < 300; x++) {
                img.setRGB(x, y, ((x / 15 + y / 15) % 2 == 0) ? 0xE0E0E0 : 0x303030); // xadrez: cenário, não estúdio
            }
        }
        var tratada = tratador.tratar(png(img), 600).orElseThrow();
        assertThat(tratada.fundoLimpo()).isFalse();
    }

    @Test
    void recusaImagemPequenaDemaisEBytesQueNaoSaoImagem() throws Exception {
        assertThat(tratador.tratar(png(new BufferedImage(80, 80, BufferedImage.TYPE_INT_RGB)), 600)).isEmpty();
        assertThat(tratador.tratar("isto não é uma imagem".getBytes(), 600)).isEmpty();
    }

    @Test
    void transparenciaViraBrancoEJpegSaiLeve() throws Exception {
        BufferedImage img = new BufferedImage(400, 400, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setColor(new Color(20, 90, 200));
        g.fillOval(100, 100, 200, 200);
        g.dispose();
        var tratada = tratador.tratar(png(img), 600).orElseThrow();
        BufferedImage saida = ImageIO.read(new ByteArrayInputStream(tratada.jpeg()));
        Color canto = new Color(saida.getRGB(5, 5));
        assertThat(canto.getRed()).isGreaterThan(245);
        assertThat(tratada.jpeg().length).isLessThan(120_000);
    }
}
