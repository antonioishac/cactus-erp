package br.com.cactusdigital.erp.agentes.conciliacao;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Regras determinísticas do casamento extrato x lançamento: mesma direção, valor exato, data dentro da tolerância e
 * semelhança de texto/documento. A pontuação (0-1) soma valor (0,55), data (até 0,25) e texto (até 0,20). Valores
 * agrupados (um crédito do banco para vários lançamentos) ficam de fora de propósito: continuam com o operador.
 * Não conhece modelo nem HTTP: é o que dá o número que o administrador vê.
 */
public final class CombinadorExtrato {

    static final BigDecimal PESO_VALOR = new BigDecimal("0.550");
    static final double PESO_DATA = 0.25;
    static final double PESO_TEXTO = 0.20;
    /** Palavras de banco que não identificam ninguém (aparecem em quase toda linha do extrato). */
    private static final Set<String> GENERICAS = Set.of("PIX", "TED", "DOC", "TRANSF", "TRANSFERENCIA", "PAGTO", "PAGAMENTO",
            "RECEBIMENTO", "RECEBIDO", "ENVIADO", "COMPRA", "CARTAO", "DEB", "CRED", "DEBITO", "CREDITO", "LIQUIDACAO", "BOLETO",
            "TARIFA", "REF", "CONTA", "BANCO", "PARA", "LTDA", "EIRELI");
    private static final Pattern NAO_ALFANUM = Pattern.compile("[^A-Z0-9]+");

    private CombinadorExtrato() {
    }

    public record ItemExtrato(Long id, LocalDate data, String historico, BigDecimal valor) {
        boolean credito() {
            return valor.signum() > 0;
        }
    }

    public record Movimento(Long id, boolean credito, LocalDate data, String historico, BigDecimal valor) {
    }

    public record Candidato(ItemExtrato item, Movimento movimento, BigDecimal pontuacao, BigDecimal pontuacaoValor,
            BigDecimal pontuacaoData, BigDecimal pontuacaoTexto, long diasDiferenca, boolean documentoEmComum, double semelhancaTexto) {

        public String justificativa() {
            StringBuilder s = new StringBuilder("Valor idêntico");
            s.append(diasDiferenca == 0 ? ", mesma data" : ", datas a " + diasDiferenca + " dia(s) de distância");
            if (documentoEmComum) {
                s.append(", número de documento em comum");
            } else if (semelhancaTexto > 0) {
                s.append(", descrição ").append(Math.round(semelhancaTexto * 100)).append("% parecida");
            } else {
                s.append(", descrições sem relação");
            }
            return s.append('.').toString();
        }
    }

    /** Todos os pares plausíveis (direção, valor exato, data na tolerância) com pontuação, do melhor para o pior. */
    public static List<Candidato> candidatos(List<ItemExtrato> itens, List<Movimento> movimentos, int toleranciaDias, BigDecimal minima) {
        List<Candidato> saida = new ArrayList<>();
        for (ItemExtrato item : itens) {
            for (Movimento mov : movimentos) {
                if (item.credito() != mov.credito() || item.valor().abs().compareTo(mov.valor()) != 0) {
                    continue;
                }
                long dias = Math.abs(ChronoUnit.DAYS.between(item.data(), mov.data()));
                if (dias > toleranciaDias) {
                    continue;
                }
                double dataPts = PESO_DATA * (1.0 - (double) dias / (toleranciaDias + 1));
                boolean documento = documentoEmComum(item.historico(), mov.historico());
                double semelhanca = documento ? 1.0 : jaccard(tokens(item.historico()), tokens(mov.historico()));
                BigDecimal ptsData = escala(dataPts);
                BigDecimal ptsTexto = escala(PESO_TEXTO * semelhanca);
                BigDecimal total = PESO_VALOR.add(ptsData).add(ptsTexto).min(BigDecimal.ONE);
                if (total.compareTo(minima) >= 0) {
                    saida.add(new Candidato(item, mov, total, PESO_VALOR, ptsData, ptsTexto, dias, documento, semelhanca));
                }
            }
        }
        saida.sort(Comparator.comparing(Candidato::pontuacao).reversed()
                .thenComparing(c -> c.item().id()).thenComparing(c -> c.movimento().id()));
        return saida;
    }

    private static BigDecimal escala(double v) {
        return BigDecimal.valueOf(v).setScale(3, RoundingMode.HALF_UP);
    }

    static Set<String> tokens(String texto) {
        Set<String> t = new HashSet<>();
        for (String p : NAO_ALFANUM.split(normalizar(texto))) {
            if (p.length() >= 3 && !GENERICAS.contains(p) && !p.chars().allMatch(Character::isDigit)) {
                t.add(p);
            }
        }
        return t;
    }

    /** Sequência de 4+ dígitos (sem zeros à esquerda) (nota, boleto, documento) presente nos dois históricos. */
    static boolean documentoEmComum(String a, String b) {
        Set<String> da = numeros(a);
        da.retainAll(numeros(b));
        return !da.isEmpty();
    }

    private static Set<String> numeros(String texto) {
        Set<String> n = new HashSet<>();
        for (String p : NAO_ALFANUM.split(normalizar(texto))) {
            if (p.length() >= 4 && p.chars().allMatch(Character::isDigit)) {
                String semZeros = p.replaceFirst("^0+", "");
                if (semZeros.length() >= 4) {
                    n.add(semZeros);
                }
            }
        }
        return n;
    }

    private static double jaccard(Set<String> a, Set<String> b) {
        if (a.isEmpty() || b.isEmpty()) {
            return 0;
        }
        Set<String> uniao = new HashSet<>(a);
        uniao.addAll(b);
        Set<String> inter = new HashSet<>(a);
        inter.retainAll(b);
        return (double) inter.size() / uniao.size();
    }

    private static String normalizar(String texto) {
        if (texto == null) {
            return "";
        }
        return Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toUpperCase();
    }
}
