package br.com.cactusdigital.erp.loja.pagamento.qr;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import javax.imageio.ImageIO;

/** Converte um {@link QrCode} em SVG (vetorial, ideal para a tela) ou PNG (para e-mail e download). */
public final class QrCodeRenderer {

    private static final int BORDA = 4; // zona de silêncio da norma

    private QrCodeRenderer() {
    }

    public static String svg(QrCode qr) {
        int total = qr.tamanho() + BORDA * 2;
        StringBuilder caminho = new StringBuilder();
        for (int y = 0; y < qr.tamanho(); y++) {
            int x = 0;
            while (x < qr.tamanho()) {
                if (!qr.escuro(x, y)) {
                    x++;
                    continue;
                }
                int inicio = x;
                while (x < qr.tamanho() && qr.escuro(x, y)) {
                    x++;
                }
                caminho.append('M').append(inicio + BORDA).append(',').append(y + BORDA).append('h').append(x - inicio)
                        .append("v1h-").append(x - inicio).append('z');
            }
        }
        return "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 " + total + ' ' + total
                + "\" shape-rendering=\"crispEdges\" role=\"img\" aria-label=\"QR Code PIX\">"
                + "<rect width=\"100%\" height=\"100%\" fill=\"#fff\"/><path d=\"" + caminho + "\" fill=\"#000\"/></svg>";
    }

    public static byte[] png(QrCode qr, int pixelsPorModulo) {
        int total = (qr.tamanho() + BORDA * 2) * pixelsPorModulo;
        BufferedImage imagem = new BufferedImage(total, total, BufferedImage.TYPE_BYTE_BINARY);
        for (int y = 0; y < total; y++) {
            for (int x = 0; x < total; x++) {
                boolean escuro = qr.escuro(x / pixelsPorModulo - BORDA, y / pixelsPorModulo - BORDA);
                imagem.setRGB(x, y, escuro ? 0xFF000000 : 0xFFFFFFFF);
            }
        }
        try (ByteArrayOutputStream saida = new ByteArrayOutputStream()) {
            ImageIO.write(imagem, "png", saida);
            return saida.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Falha ao gerar o PNG do QR Code", e);
        }
    }
}
