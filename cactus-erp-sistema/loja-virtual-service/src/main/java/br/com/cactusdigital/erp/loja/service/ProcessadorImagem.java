package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.loja.exception.LojaVirtualErrorCode;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Iterator;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

/**
 * Regrava JPEG e PNG antes de publicar: reduz ao lado máximo e descarta os metadados (foto de celular costuma
 * levar a localização GPS). A rotação indicada no EXIF é aplicada antes, senão a foto sairia deitada. WebP não
 * tem leitor no Java e passa como veio.
 */
final class ProcessadorImagem {

    static final int LADO_MAXIMO = 1600;
    /** Teto de pixels antes de decodificar: um arquivo pequeno pode declarar uma imagem gigante. */
    private static final long PIXELS_MAXIMOS = 40_000_000L;

    private ProcessadorImagem() {
    }

    static byte[] processar(byte[] original, String contentType) {
        if ("image/webp".equals(contentType)) {
            return original;
        }
        boolean jpeg = "image/jpeg".equals(contentType);
        BufferedImage imagem = ler(original);
        BufferedImage saida = redesenhar(imagem, jpeg ? orientacao(original) : 1, jpeg);
        try (ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
            ImageIO.write(saida, jpeg ? "jpg" : "png", bytes);
            return bytes.toByteArray();
        } catch (IOException e) {
            throw new BusinessException(LojaVirtualErrorCode.IMAGEM_ARMAZENAMENTO);
        }
    }

    private static BufferedImage ler(byte[] bytes) {
        try (ImageInputStream entrada = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            Iterator<ImageReader> leitores = ImageIO.getImageReaders(entrada);
            if (!leitores.hasNext()) {
                throw new BusinessException(LojaVirtualErrorCode.IMAGEM_FORMATO_INVALIDO);
            }
            ImageReader leitor = leitores.next();
            try {
                leitor.setInput(entrada);
                if ((long) leitor.getWidth(0) * leitor.getHeight(0) > PIXELS_MAXIMOS) {
                    throw new BusinessException(LojaVirtualErrorCode.IMAGEM_GRANDE);
                }
                return leitor.read(0);
            } finally {
                leitor.dispose();
            }
        } catch (IOException | IllegalArgumentException e) {
            throw new BusinessException(LojaVirtualErrorCode.IMAGEM_FORMATO_INVALIDO);
        }
    }

    private static BufferedImage redesenhar(BufferedImage imagem, int orientacao, boolean jpeg) {
        double escala = Math.min(1.0, (double) LADO_MAXIMO / Math.max(imagem.getWidth(), imagem.getHeight()));
        int largura = Math.max(1, (int) Math.round(imagem.getWidth() * escala));
        int altura = Math.max(1, (int) Math.round(imagem.getHeight() * escala));
        Image reduzida = escala < 1 ? imagem.getScaledInstance(largura, altura, Image.SCALE_SMOOTH) : imagem;

        boolean deitada = orientacao >= 5;
        BufferedImage saida = new BufferedImage(deitada ? altura : largura, deitada ? largura : altura,
                jpeg ? BufferedImage.TYPE_INT_RGB : BufferedImage.TYPE_INT_ARGB);
        // matrizes da especificação EXIF: (x, y) da foto armazenada para a posição de exibição
        AffineTransform giro = switch (orientacao) {
            case 2 -> new AffineTransform(-1, 0, 0, 1, largura, 0);
            case 3 -> new AffineTransform(-1, 0, 0, -1, largura, altura);
            case 4 -> new AffineTransform(1, 0, 0, -1, 0, altura);
            case 5 -> new AffineTransform(0, 1, 1, 0, 0, 0);
            case 6 -> new AffineTransform(0, 1, -1, 0, altura, 0);
            case 7 -> new AffineTransform(0, -1, -1, 0, altura, largura);
            case 8 -> new AffineTransform(0, -1, 1, 0, 0, largura);
            default -> new AffineTransform();
        };
        Graphics2D g = saida.createGraphics();
        g.setTransform(giro);
        g.drawImage(reduzida, 0, 0, null);
        g.dispose();
        return saida;
    }

    /** Tag 0x0112 do bloco EXIF (APP1); 1 (sem giro) quando não há ou está malformado. */
    static int orientacao(byte[] jpeg) {
        try {
            ByteBuffer b = ByteBuffer.wrap(jpeg);
            b.position(2);
            while (b.remaining() > 4) {
                int marcador = b.getShort() & 0xFFFF;
                int tamanho = b.getShort() & 0xFFFF;
                if (marcador == 0xFFDA) {
                    break;
                }
                int fim = b.position() + tamanho - 2;
                if (marcador == 0xFFE1 && tamanho > 14 && b.getInt() == 0x45786966 && b.getShort() == 0) {
                    int tiff = b.position();
                    b.order(b.getShort() == 0x4949 ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN);
                    b.position(tiff + 4);
                    b.position(tiff + b.getInt());
                    for (int i = b.getShort() & 0xFFFF; i > 0; i--) {
                        int tag = b.getShort() & 0xFFFF;
                        b.position(b.position() + 6);
                        int valor = b.getShort() & 0xFFFF;
                        b.position(b.position() + 2);
                        if (tag == 0x0112) {
                            return valor >= 1 && valor <= 8 ? valor : 1;
                        }
                    }
                    return 1;
                }
                b.position(fim);
            }
        } catch (IllegalArgumentException | java.nio.BufferUnderflowException e) {
            // EXIF truncado: segue sem girar
        }
        return 1;
    }
}
