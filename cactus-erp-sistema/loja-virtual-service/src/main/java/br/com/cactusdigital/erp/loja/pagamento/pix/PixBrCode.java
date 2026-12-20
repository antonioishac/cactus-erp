package br.com.cactusdigital.erp.loja.pagamento.pix;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.Locale;

/**
 * Gerador do payload "PIX copia e cola" (BR Code, EMV QRCPS-MPM) conforme o Manual de Padrões do Banco Central:
 * campos TLV (id de 2 dígitos + tamanho de 2 dígitos + valor), CRC16/CCITT-FALSE no fim. Gera o PIX estático com chave
 * e valor definidos (o formato aceito por qualquer app de banco).
 */
public final class PixBrCode {

    private PixBrCode() {
    }

    /**
     * @param chave          chave PIX do recebedor (CPF/CNPJ, e-mail, telefone +55… ou aleatória)
     * @param nomeRecebedor  até 25 caracteres (truncado e sem acentos)
     * @param cidade         até 15 caracteres (truncada e sem acentos)
     * @param valor          valor em reais (2 casas); {@code null} deixa o comprador digitar
     * @param txid           identificador da cobrança, 1–25 alfanuméricos ({@code null} → "***")
     */
    public static String gerar(String chave, String nomeRecebedor, String cidade, BigDecimal valor, String txid) {
        if (chave == null || chave.isBlank()) {
            throw new IllegalArgumentException("Chave PIX obrigatória");
        }
        String conta = tlv("00", "br.gov.bcb.pix") + tlv("01", chave.trim());
        StringBuilder sb = new StringBuilder()
                .append(tlv("00", "01"))
                .append(tlv("01", "12")) // uso único
                .append(tlv("26", conta))
                .append(tlv("52", "0000"))
                .append(tlv("53", "986"));
        if (valor != null) {
            sb.append(tlv("54", valor.setScale(2, RoundingMode.HALF_UP).toPlainString()));
        }
        sb.append(tlv("58", "BR"))
                .append(tlv("59", limpar(nomeRecebedor, 25, "LOJA")))
                .append(tlv("60", limpar(cidade, 15, "BRASIL")))
                .append(tlv("62", tlv("05", txidValido(txid))));
        sb.append("6304");
        return sb.append(Crc16Ccitt.hex(sb.toString().getBytes(StandardCharsets.US_ASCII))).toString();
    }

    /** Confere o CRC de um payload (os 4 últimos caracteres) — usado para validar o que foi gerado. */
    public static boolean crcValido(String payload) {
        if (payload == null || payload.length() < 8 || !payload.regionMatches(payload.length() - 8, "6304", 0, 4)) {
            return false;
        }
        String semCrc = payload.substring(0, payload.length() - 4);
        return Crc16Ccitt.hex(semCrc.getBytes(StandardCharsets.US_ASCII)).equalsIgnoreCase(payload.substring(payload.length() - 4));
    }

    static String tlv(String id, String valor) {
        if (valor.length() > 99) {
            throw new IllegalArgumentException("Campo " + id + " grande demais para o BR Code");
        }
        return id + String.format("%02d", valor.length()) + valor;
    }

    private static String txidValido(String txid) {
        if (txid == null || txid.isBlank()) {
            return "***";
        }
        String limpo = txid.replaceAll("[^A-Za-z0-9]", "");
        if (limpo.isEmpty()) {
            return "***";
        }
        return limpo.length() > 25 ? limpo.substring(0, 25) : limpo;
    }

    private static String limpar(String texto, int max, String padrao) {
        if (texto == null || texto.isBlank()) {
            return padrao;
        }
        String s = Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .replaceAll("[^A-Za-z0-9 ]", "").trim().toUpperCase(Locale.ROOT);
        if (s.isEmpty()) {
            return padrao;
        }
        return s.length() > max ? s.substring(0, max).trim() : s;
    }
}
