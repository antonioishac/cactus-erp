package br.com.cactusdigital.erp.agentes.qualidade;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Padrão de descrição de produto, por regra: sem espaços sobrando ou duplicados, abreviações comuns por extenso,
 * "Caixa Alta/Baixa" (descrição toda maiúscula ou toda minúscula) em Título e medidas no formato 500g, 350ml, 2L.
 * Descrição com caixa mista é respeitada (marca pode ter grafia própria): só espaços, abreviações e medidas mudam.
 */
public final class NormalizadorDescricao {

    private static final Map<String, String> ABREVIACOES = Map.ofEntries(
            Map.entry("refrig", "Refrigerante"), Map.entry("refri", "Refrigerante"), Map.entry("choc", "Chocolate"),
            Map.entry("bisc", "Biscoito"), Map.entry("pct", "Pacote"), Map.entry("cx", "Caixa"), Map.entry("unid", "Unidade"),
            Map.entry("deterg", "Detergente"), Map.entry("amac", "Amaciante"), Map.entry("shamp", "Shampoo"),
            Map.entry("c/", "com"), Map.entry("s/", "sem"));
    private static final Set<String> PALAVRAS_PEQUENAS = Set.of("de", "da", "do", "das", "dos", "e", "com", "sem", "para", "em", "a", "o", "ao");
    private static final Set<String> SIGLAS = Set.of("tv", "led", "usb", "uv", "pvc", "gps", "dvd", "lcd", "hd", "ssd", "rj", "pet", "gtin", "ncm", "ean");
    private static final Pattern MEDIDA = Pattern.compile("^(\\d+(?:[.,]\\d+)?)(ml|l|kg|g|mg|cm|mm|m|un)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern SO_LETRAS = Pattern.compile("^\\p{L}+$");
    private static final Pattern CARACTERE_ESTRANHO = Pattern.compile("[^\\p{L}\\p{N} .,%/()+&'\\-]");
    private static final String VOGAIS = "aeiouáéíóúâêôãõàü";

    private NormalizadorDescricao() {
    }

    public static String normalizar(String descricao) {
        if (descricao == null) {
            return null;
        }
        String[] palavras = descricao.strip().split("\\s+");
        boolean caixaUnica = caixaUnica(String.join(" ", java.util.Arrays.stream(palavras).filter(w -> !MEDIDA.matcher(w).matches()).toList()));
        StringBuilder saida = new StringBuilder();
        for (int i = 0; i < palavras.length; i++) {
            String palavra = palavras[i];
            if (palavra.isEmpty()) {
                continue;
            }
            if (saida.length() > 0) {
                saida.append(' ');
            }
            saida.append(ajustar(palavra, caixaUnica, saida.length() == 0));
        }
        return saida.toString();
    }

    /** Chave para achar duplicados: sem acento, caixa, pontuação e espaço entre número e medida (500 g = 500g). */
    public static String chave(String descricao) {
        if (descricao == null) {
            return "";
        }
        String t = Normalizer.normalize(normalizar(descricao), Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").strip();
        return t.replaceAll("(\\d)\\s+(ml|l|kg|g|mg|cm|mm|m|un)\\b", "$1$2");
    }

    /** Descrição que a regra não consegue deixar legível (símbolos estranhos ou palavras sem vogal): vai para o modelo. */
    public static boolean suspeita(String normalizada) {
        if (normalizada == null || normalizada.isBlank()) {
            return false;
        }
        if (CARACTERE_ESTRANHO.matcher(normalizada).find()) {
            return true;
        }
        for (String palavra : normalizada.split(" ")) {
            if (palavra.length() >= 3 && SO_LETRAS.matcher(palavra).matches() && semVogal(palavra)
                    && !SIGLAS.contains(palavra.toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }

    private static String ajustar(String palavra, boolean caixaUnica, boolean primeira) {
        String minuscula = palavra.toLowerCase(Locale.ROOT);
        String semPonto = minuscula.endsWith(".") ? minuscula.substring(0, minuscula.length() - 1) : minuscula;
        String abreviada = ABREVIACOES.get(semPonto);
        if (abreviada != null) {
            return abreviada;
        }
        Matcher medida = MEDIDA.matcher(palavra);
        if (medida.matches()) {
            String unidade = medida.group(2).toLowerCase(Locale.ROOT);
            return medida.group(1) + ("l".equals(unidade) ? "L" : unidade);
        }
        if (!caixaUnica) {
            return palavra;
        }
        if (SIGLAS.contains(semPonto)) {
            return palavra.toUpperCase(Locale.ROOT);
        }
        if (!primeira && PALAVRAS_PEQUENAS.contains(minuscula)) {
            return minuscula;
        }
        return minuscula.substring(0, 1).toUpperCase(Locale.ROOT) + minuscula.substring(1);
    }

    /** Toda maiúscula ou toda minúscula (ignorando o que não é letra), com pelo menos 3 letras para valer. */
    private static boolean caixaUnica(String texto) {
        int letras = 0;
        boolean maiuscula = false;
        boolean minuscula = false;
        for (char c : texto.toCharArray()) {
            if (Character.isLetter(c)) {
                letras++;
                maiuscula |= Character.isUpperCase(c);
                minuscula |= Character.isLowerCase(c);
            }
        }
        return letras >= 3 && !(maiuscula && minuscula);
    }

    private static boolean semVogal(String palavra) {
        String minuscula = palavra.toLowerCase(Locale.ROOT);
        for (int i = 0; i < minuscula.length(); i++) {
            if (VOGAIS.indexOf(minuscula.charAt(i)) >= 0) {
                return false;
            }
        }
        return true;
    }
}
