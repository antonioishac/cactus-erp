package br.com.cactusdigital.erp.loja.pagamento.qr;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Codificador de QR Code (ISO 18004) só no modo byte, versões 1 a 10, correção de erro L ou M — o suficiente para um
 * BR Code PIX (até ~270 bytes). Sem dependências externas. Escolhe a menor versão em que o texto cabe, tentando
 * primeiro M e caindo para L, e o melhor dos 8 padrões de máscara pelas quatro regras de penalidade da norma.
 */
public final class QrCode {

    private static final int VERSAO_MAX = 10;
    private static final int[] ECC_POR_BLOCO_L = {7, 10, 15, 20, 26, 18, 20, 24, 30, 18};
    private static final int[] BLOCOS_L = {1, 1, 1, 1, 1, 2, 2, 2, 2, 4};
    private static final int[] ECC_POR_BLOCO_M = {10, 16, 26, 18, 24, 16, 18, 22, 22, 26};
    private static final int[] BLOCOS_M = {1, 1, 1, 2, 2, 4, 4, 4, 5, 5};
    private static final int[][] ALINHAMENTO = {
        {}, {6, 18}, {6, 22}, {6, 26}, {6, 30}, {6, 34}, {6, 22, 38}, {6, 24, 42}, {6, 26, 46}, {6, 28, 50}};
    private static final boolean[] PADRAO = {true, false, true, true, true, false, true};

    private final int versao;
    private final int tamanho;
    private final boolean[][] modulos;
    private final boolean[][] funcao;

    private QrCode(int versao, boolean nivelM, byte[] dados) {
        this.versao = versao;
        this.tamanho = versao * 4 + 17;
        this.modulos = new boolean[tamanho][tamanho];
        this.funcao = new boolean[tamanho][tamanho];
        desenharFuncoes();
        posicionar(intercalar(dados, nivelM));
        int melhor = 0;
        int menor = Integer.MAX_VALUE;
        for (int m = 0; m < 8; m++) {
            mascarar(m);
            desenharFormato(nivelM, m);
            int p = penalidade();
            if (p < menor) {
                menor = p;
                melhor = m;
            }
            mascarar(m); // aplicar de novo desfaz
        }
        mascarar(melhor);
        desenharFormato(nivelM, melhor);
    }

    /** Codifica o texto (UTF-8). Lança {@link IllegalArgumentException} se não couber na versão 10-L. */
    public static QrCode codificar(String texto) {
        byte[] bytes = texto.getBytes(StandardCharsets.UTF_8);
        for (boolean m : new boolean[] {true, false}) {
            for (int v = 1; v <= VERSAO_MAX; v++) {
                int capacidadeBits = palavrasDados(v, m) * 8;
                int bitsContagem = v < 10 ? 8 : 16;
                if (4 + bitsContagem + bytes.length * 8 <= capacidadeBits) {
                    return new QrCode(v, m, montarDados(bytes, v, capacidadeBits));
                }
            }
        }
        throw new IllegalArgumentException("Texto grande demais para o QR Code (" + bytes.length + " bytes)");
    }

    public int tamanho() {
        return tamanho;
    }

    public int versao() {
        return versao;
    }

    public boolean escuro(int x, int y) {
        return x >= 0 && y >= 0 && x < tamanho && y < tamanho && modulos[y][x];
    }

    // ---------------------------------------------------------------- dados

    private static byte[] montarDados(byte[] bytes, int versao, int capacidadeBits) {
        List<Boolean> bits = new ArrayList<>();
        anexar(bits, 0b0100, 4);
        anexar(bits, bytes.length, versao < 10 ? 8 : 16);
        for (byte b : bytes) {
            anexar(bits, b & 0xFF, 8);
        }
        anexar(bits, 0, Math.min(4, capacidadeBits - bits.size()));
        while (bits.size() % 8 != 0) {
            bits.add(false);
        }
        byte[] resultado = new byte[capacidadeBits / 8];
        for (int i = 0; i < bits.size(); i++) {
            if (bits.get(i)) {
                resultado[i >> 3] |= (byte) (1 << (7 - (i & 7)));
            }
        }
        boolean alterna = true;
        for (int i = bits.size() / 8; i < resultado.length; i++) {
            resultado[i] = (byte) (alterna ? 0xEC : 0x11);
            alterna = !alterna;
        }
        return resultado;
    }

    private static void anexar(List<Boolean> bits, int valor, int quantidade) {
        for (int i = quantidade - 1; i >= 0; i--) {
            bits.add(((valor >>> i) & 1) != 0);
        }
    }

    private static int modulosBrutos(int v) {
        int r = (16 * v + 128) * v + 64;
        if (v >= 2) {
            int n = v / 7 + 2;
            r -= (25 * n - 10) * n - 55;
            if (v >= 7) {
                r -= 36;
            }
        }
        return r;
    }

    private static int palavrasDados(int v, boolean m) {
        int ecc = (m ? ECC_POR_BLOCO_M : ECC_POR_BLOCO_L)[v - 1];
        int blocos = (m ? BLOCOS_M : BLOCOS_L)[v - 1];
        return modulosBrutos(v) / 8 - ecc * blocos;
    }

    private byte[] intercalar(byte[] dados, boolean m) {
        int eccLen = (m ? ECC_POR_BLOCO_M : ECC_POR_BLOCO_L)[versao - 1];
        int nBlocos = (m ? BLOCOS_M : BLOCOS_L)[versao - 1];
        int brutas = modulosBrutos(versao) / 8;
        int curtos = nBlocos - brutas % nBlocos;
        int tamCurto = brutas / nBlocos;
        int[] gerador = geradorRs(eccLen);
        byte[][] blocos = new byte[nBlocos][];
        int k = 0;
        for (int i = 0; i < nBlocos; i++) {
            int tamDados = tamCurto - eccLen + (i < curtos ? 0 : 1);
            byte[] dat = Arrays.copyOfRange(dados, k, k + tamDados);
            k += tamDados;
            byte[] ecc = restoRs(dat, gerador);
            byte[] bloco = new byte[tamCurto + 1];
            System.arraycopy(dat, 0, bloco, 0, dat.length);
            System.arraycopy(ecc, 0, bloco, bloco.length - eccLen, eccLen);
            blocos[i] = bloco;
        }
        byte[] saida = new byte[brutas];
        int p = 0;
        for (int i = 0; i < blocos[0].length; i++) {
            for (int j = 0; j < nBlocos; j++) {
                if (i != tamCurto - eccLen || j >= curtos) {
                    saida[p++] = blocos[j][i];
                }
            }
        }
        return saida;
    }

    // ------------------------------------------------------ Reed-Solomon

    private static int mulGf(int x, int y) {
        int z = 0;
        for (int i = 7; i >= 0; i--) {
            z = (z << 1) ^ ((z >>> 7) * 0x11D);
            z ^= ((y >>> i) & 1) * x;
        }
        return z;
    }

    private static int[] geradorRs(int grau) {
        int[] r = new int[grau];
        r[grau - 1] = 1;
        int raiz = 1;
        for (int i = 0; i < grau; i++) {
            for (int j = 0; j < grau; j++) {
                r[j] = mulGf(r[j], raiz);
                if (j + 1 < grau) {
                    r[j] ^= r[j + 1];
                }
            }
            raiz = mulGf(raiz, 2);
        }
        return r;
    }

    private static byte[] restoRs(byte[] dados, int[] gerador) {
        int[] r = new int[gerador.length];
        for (byte b : dados) {
            int fator = (b ^ r[0]) & 0xFF;
            System.arraycopy(r, 1, r, 0, r.length - 1);
            r[r.length - 1] = 0;
            for (int i = 0; i < r.length; i++) {
                r[i] ^= mulGf(gerador[i], fator);
            }
        }
        byte[] saida = new byte[r.length];
        for (int i = 0; i < r.length; i++) {
            saida[i] = (byte) r[i];
        }
        return saida;
    }

    // ------------------------------------------------------- desenho

    private void def(int x, int y, boolean escuro) {
        modulos[y][x] = escuro;
        funcao[y][x] = true;
    }

    private void desenharFuncoes() {
        for (int i = 0; i < tamanho; i++) {
            def(6, i, i % 2 == 0);
            def(i, 6, i % 2 == 0);
        }
        localizador(3, 3);
        localizador(tamanho - 4, 3);
        localizador(3, tamanho - 4);
        int[] pos = ALINHAMENTO[versao - 1];
        for (int i = 0; i < pos.length; i++) {
            for (int j = 0; j < pos.length; j++) {
                boolean canto = (i == 0 && j == 0) || (i == 0 && j == pos.length - 1) || (i == pos.length - 1 && j == 0);
                if (!canto) {
                    alinhamento(pos[i], pos[j]);
                }
            }
        }
        desenharFormato(true, 0); // reserva a área
        if (versao >= 7) {
            int resto = versao;
            for (int i = 0; i < 12; i++) {
                resto = (resto << 1) ^ ((resto >>> 11) * 0x1F25);
            }
            int bits = versao << 12 | resto;
            for (int i = 0; i < 18; i++) {
                boolean b = ((bits >>> i) & 1) != 0;
                int a = tamanho - 11 + i % 3;
                int c = i / 3;
                def(a, c, b);
                def(c, a, b);
            }
        }
    }

    private void localizador(int cx, int cy) {
        for (int dy = -4; dy <= 4; dy++) {
            for (int dx = -4; dx <= 4; dx++) {
                int dist = Math.max(Math.abs(dx), Math.abs(dy));
                int x = cx + dx;
                int y = cy + dy;
                if (x >= 0 && x < tamanho && y >= 0 && y < tamanho) {
                    def(x, y, dist != 2 && dist != 4);
                }
            }
        }
    }

    private void alinhamento(int cx, int cy) {
        for (int dy = -2; dy <= 2; dy++) {
            for (int dx = -2; dx <= 2; dx++) {
                def(cx + dx, cy + dy, Math.max(Math.abs(dx), Math.abs(dy)) != 1);
            }
        }
    }

    private void desenharFormato(boolean nivelM, int mascara) {
        int dados = (nivelM ? 0 : 1) << 3 | mascara; // M=00, L=01
        int resto = dados;
        for (int i = 0; i < 10; i++) {
            resto = (resto << 1) ^ ((resto >>> 9) * 0x537);
        }
        int bits = (dados << 10 | resto) ^ 0x5412;
        for (int i = 0; i <= 5; i++) {
            def(8, i, bit(bits, i));
        }
        def(8, 7, bit(bits, 6));
        def(8, 8, bit(bits, 7));
        def(7, 8, bit(bits, 8));
        for (int i = 9; i < 15; i++) {
            def(14 - i, 8, bit(bits, i));
        }
        for (int i = 0; i < 8; i++) {
            def(tamanho - 1 - i, 8, bit(bits, i));
        }
        for (int i = 8; i < 15; i++) {
            def(8, tamanho - 15 + i, bit(bits, i));
        }
        def(8, tamanho - 8, true);
    }

    private static boolean bit(int valor, int i) {
        return ((valor >>> i) & 1) != 0;
    }

    private void posicionar(byte[] palavras) {
        int i = 0;
        for (int direita = tamanho - 1; direita >= 1; direita -= 2) {
            if (direita == 6) {
                direita = 5;
            }
            for (int vert = 0; vert < tamanho; vert++) {
                for (int j = 0; j < 2; j++) {
                    int x = direita - j;
                    boolean sobe = ((direita + 1) & 2) == 0;
                    int y = sobe ? tamanho - 1 - vert : vert;
                    if (!funcao[y][x] && i < palavras.length * 8) {
                        modulos[y][x] = bit(palavras[i >>> 3], 7 - (i & 7));
                        i++;
                    }
                }
            }
        }
    }

    private void mascarar(int m) {
        for (int y = 0; y < tamanho; y++) {
            for (int x = 0; x < tamanho; x++) {
                boolean inverte = switch (m) {
                    case 0 -> (x + y) % 2 == 0;
                    case 1 -> y % 2 == 0;
                    case 2 -> x % 3 == 0;
                    case 3 -> (x + y) % 3 == 0;
                    case 4 -> (x / 3 + y / 2) % 2 == 0;
                    case 5 -> x * y % 2 + x * y % 3 == 0;
                    case 6 -> (x * y % 2 + x * y % 3) % 2 == 0;
                    default -> ((x + y) % 2 + x * y % 3) % 2 == 0;
                };
                if (!funcao[y][x] && inverte) {
                    modulos[y][x] ^= true;
                }
            }
        }
    }

    private int penalidade() {
        int p = 0;
        int escuros = 0;
        for (int y = 0; y < tamanho; y++) {
            for (int x = 0; x < tamanho; x++) {
                if (modulos[y][x]) {
                    escuros++;
                }
            }
        }
        for (int a = 0; a < tamanho; a++) {
            p += corridas(a, true) + corridas(a, false);
            p += padraoLocalizador(a, true) + padraoLocalizador(a, false);
        }
        for (int y = 0; y < tamanho - 1; y++) {
            for (int x = 0; x < tamanho - 1; x++) {
                boolean c = modulos[y][x];
                if (c == modulos[y][x + 1] && c == modulos[y + 1][x] && c == modulos[y + 1][x + 1]) {
                    p += 3;
                }
            }
        }
        int total = tamanho * tamanho;
        int k = (Math.abs(escuros * 20 - total * 10) + total - 1) / total - 1;
        return p + Math.max(k, 0) * 10;
    }

    private boolean m(int a, int b, boolean linha) {
        return linha ? modulos[a][b] : modulos[b][a];
    }

    private int corridas(int a, boolean linha) {
        int p = 0;
        int run = 1;
        for (int b = 1; b < tamanho; b++) {
            if (m(a, b, linha) == m(a, b - 1, linha)) {
                run++;
            } else {
                if (run >= 5) {
                    p += run - 2;
                }
                run = 1;
            }
        }
        return run >= 5 ? p + run - 2 : p;
    }

    private int padraoLocalizador(int a, boolean linha) {
        int p = 0;
        for (int b = 0; b + 7 <= tamanho; b++) {
            boolean ok = true;
            for (int i = 0; i < 7 && ok; i++) {
                ok = m(a, b + i, linha) == PADRAO[i];
            }
            if (!ok) {
                continue;
            }
            boolean antes = true;
            for (int i = 1; i <= 4; i++) {
                antes &= b - i < 0 || !m(a, b - i, linha);
            }
            boolean depois = true;
            for (int i = 0; i < 4; i++) {
                depois &= b + 7 + i >= tamanho || !m(a, b + 7 + i, linha);
            }
            if (antes || depois) {
                p += 40;
            }
        }
        return p;
    }
}
