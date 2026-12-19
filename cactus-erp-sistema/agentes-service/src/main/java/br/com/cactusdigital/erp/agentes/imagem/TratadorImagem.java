package br.com.cactusdigital.erp.agentes.imagem;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayDeque;
import java.util.HexFormat;
import java.util.Optional;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import org.springframework.stereotype.Component;

/**
 * Deixa a foto pronta para PDV e loja, de forma determinística (sem modelo): achata transparência no branco, limpa o
 * fundo quando ele é liso, recorta a margem, centraliza num quadrado branco e comprime em JPEG leve (o PDV carrega a
 * foto por URL, então peso importa).
 */
@Component
public class TratadorImagem {

    static final int MENOR_LADO_ACEITAVEL = 120;
    private static final int TOLERANCIA_FUNDO = 30;
    private static final float QUALIDADE_JPEG = 0.88f;

    public record Tratada(byte[] jpeg, int larguraOriginal, int alturaOriginal, String sha256, boolean fundoLimpo) {
    }

    public Optional<Tratada> tratar(byte[] original, int tamanhoSaida) {
        BufferedImage lida = ler(original);
        if (lida == null || Math.min(lida.getWidth(), lida.getHeight()) < MENOR_LADO_ACEITAVEL) {
            return Optional.empty();
        }
        BufferedImage rgb = achatar(lida);
        boolean limpo = limparFundoLiso(rgb);
        BufferedImage recortada = recortar(rgb);
        BufferedImage saida = centralizar(recortada, tamanhoSaida);
        byte[] jpeg = jpeg(saida);
        return Optional.of(new Tratada(jpeg, lida.getWidth(), lida.getHeight(), sha256(jpeg), limpo));
    }

    private static BufferedImage ler(byte[] bytes) {
        try {
            return ImageIO.read(new ByteArrayInputStream(bytes));
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /** Transparência vira branco (JPEG não tem alfa). */
    private static BufferedImage achatar(BufferedImage origem) {
        BufferedImage rgb = new BufferedImage(origem.getWidth(), origem.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = rgb.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, rgb.getWidth(), rgb.getHeight());
        g.drawImage(origem, 0, 0, null);
        g.dispose();
        return rgb;
    }

    /**
     * Se a borda é de uma cor só (fundo de estúdio) e clara, pinta de branco tudo o que é contíguo à borda e parecido
     * com ela. Não inventa nada: foto com fundo de cenário (borda variada) passa intacta.
     */
    static boolean limparFundoLiso(BufferedImage img) {
        int w = img.getWidth();
        int h = img.getHeight();
        long r = 0;
        long gg = 0;
        long b = 0;
        long n = 0;
        for (int x = 0; x < w; x++) {
            for (int y : new int[] {0, h - 1}) {
                int c = img.getRGB(x, y);
                r += (c >> 16) & 255; gg += (c >> 8) & 255; b += c & 255; n++;
            }
        }
        for (int y = 1; y < h - 1; y++) {
            for (int x : new int[] {0, w - 1}) {
                int c = img.getRGB(x, y);
                r += (c >> 16) & 255; gg += (c >> 8) & 255; b += c & 255; n++;
            }
        }
        int mr = (int) (r / n);
        int mg = (int) (gg / n);
        int mb = (int) (b / n);
        if ((mr + mg + mb) / 3 < 170) {
            return false; // fundo escuro/colorido: não mexe
        }
        long desvio = 0;
        for (int x = 0; x < w; x += Math.max(1, w / 64)) {
            desvio += distancia(img.getRGB(x, 0), mr, mg, mb) + distancia(img.getRGB(x, h - 1), mr, mg, mb);
        }
        for (int y = 0; y < h; y += Math.max(1, h / 64)) {
            desvio += distancia(img.getRGB(0, y), mr, mg, mb) + distancia(img.getRGB(w - 1, y), mr, mg, mb);
        }
        if (desvio / (long) (2 * (Math.max(w, h) / Math.max(1, Math.min(w, h) / 64) + 1)) > TOLERANCIA_FUNDO / 2) {
            return false; // borda não é uniforme
        }
        boolean[] visitado = new boolean[w * h];
        ArrayDeque<int[]> fila = new ArrayDeque<>();
        for (int x = 0; x < w; x++) {
            empilhar(img, visitado, fila, x, 0, mr, mg, mb);
            empilhar(img, visitado, fila, x, h - 1, mr, mg, mb);
        }
        for (int y = 0; y < h; y++) {
            empilhar(img, visitado, fila, 0, y, mr, mg, mb);
            empilhar(img, visitado, fila, w - 1, y, mr, mg, mb);
        }
        int branco = 0xFFFFFF;
        while (!fila.isEmpty()) {
            int[] p = fila.poll();
            img.setRGB(p[0], p[1], branco);
            int[][] vizinhos = {{p[0] + 1, p[1]}, {p[0] - 1, p[1]}, {p[0], p[1] + 1}, {p[0], p[1] - 1}};
            for (int[] v : vizinhos) {
                if (v[0] >= 0 && v[1] >= 0 && v[0] < w && v[1] < h) {
                    empilhar(img, visitado, fila, v[0], v[1], mr, mg, mb);
                }
            }
        }
        return true;
    }

    private static void empilhar(BufferedImage img, boolean[] visitado, ArrayDeque<int[]> fila, int x, int y, int mr, int mg, int mb) {
        int i = y * img.getWidth() + x;
        if (!visitado[i] && distancia(img.getRGB(x, y), mr, mg, mb) <= TOLERANCIA_FUNDO) {
            visitado[i] = true;
            fila.add(new int[] {x, y});
        }
    }

    private static int distancia(int rgb, int mr, int mg, int mb) {
        return Math.abs(((rgb >> 16) & 255) - mr) + Math.abs(((rgb >> 8) & 255) - mg) + Math.abs((rgb & 255) - mb);
    }

    /** Recorta as margens brancas, deixando 4% de respiro. */
    static BufferedImage recortar(BufferedImage img) {
        int w = img.getWidth();
        int h = img.getHeight();
        int minX = w;
        int minY = h;
        int maxX = -1;
        int maxY = -1;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (distancia(img.getRGB(x, y), 255, 255, 255) > 24) {
                    minX = Math.min(minX, x);
                    maxX = Math.max(maxX, x);
                    minY = Math.min(minY, y);
                    maxY = Math.max(maxY, y);
                }
            }
        }
        if (maxX < 0) {
            return img; // tudo branco: deixa como está (o avaliador vai recusar)
        }
        int folga = (int) (Math.max(maxX - minX, maxY - minY) * 0.04);
        int x0 = Math.max(0, minX - folga);
        int y0 = Math.max(0, minY - folga);
        int x1 = Math.min(w - 1, maxX + folga);
        int y1 = Math.min(h - 1, maxY + folga);
        return img.getSubimage(x0, y0, x1 - x0 + 1, y1 - y0 + 1);
    }

    static BufferedImage centralizar(BufferedImage img, int lado) {
        int miolo = (int) (lado * 0.92);
        double escala = Math.min((double) miolo / img.getWidth(), (double) miolo / img.getHeight());
        int nw = Math.max(1, (int) Math.round(img.getWidth() * escala));
        int nh = Math.max(1, (int) Math.round(img.getHeight() * escala));
        BufferedImage saida = new BufferedImage(lado, lado, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = saida.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, lado, lado);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(img, (lado - nw) / 2, (lado - nh) / 2, nw, nh, null);
        g.dispose();
        return saida;
    }

    private static byte[] jpeg(BufferedImage img) {
        ImageWriter escritor = ImageIO.getImageWritersByFormatName("jpeg").next();
        try (ByteArrayOutputStream saida = new ByteArrayOutputStream();
                MemoryCacheImageOutputStream fluxo = new MemoryCacheImageOutputStream(saida)) {
            ImageWriteParam parametros = escritor.getDefaultWriteParam();
            parametros.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            parametros.setCompressionQuality(QUALIDADE_JPEG);
            escritor.setOutput(fluxo);
            escritor.write(null, new IIOImage(img, null, null), parametros);
            fluxo.flush();
            return saida.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Falha ao gerar o JPEG", e);
        } finally {
            escritor.dispose();
        }
    }

    static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
