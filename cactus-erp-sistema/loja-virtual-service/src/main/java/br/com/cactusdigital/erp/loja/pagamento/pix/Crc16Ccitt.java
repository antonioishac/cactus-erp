package br.com.cactusdigital.erp.loja.pagamento.pix;

/** CRC16/CCITT-FALSE (polinômio 0x1021, valor inicial 0xFFFF) — o CRC do BR Code PIX. {@code "123456789"} → {@code 29B1}. */
public final class Crc16Ccitt {

    private Crc16Ccitt() {
    }

    public static int calcular(byte[] dados) {
        int crc = 0xFFFF;
        for (byte b : dados) {
            crc ^= (b & 0xFF) << 8;
            for (int i = 0; i < 8; i++) {
                crc = (crc & 0x8000) != 0 ? (crc << 1) ^ 0x1021 : crc << 1;
                crc &= 0xFFFF;
            }
        }
        return crc;
    }

    /** 4 caracteres hexadecimais maiúsculos, com zeros à esquerda. */
    public static String hex(byte[] dados) {
        return String.format("%04X", calcular(dados));
    }
}
