package br.com.cactuserp.pdv.config;

import java.lang.management.ManagementFactory;
import java.util.Map;
import java.util.TreeMap;
import javafx.application.Platform;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Instrumentação simples de desempenho: tempo de subida (JVM → contexto Spring → 1ª tela), memória e threads.
 * Sempre registra as marcas de startup (custo desprezível). Com {@code -Dcactus.pdv.medicao=true} liga também um
 * vigia da thread de UI (mede o atraso de um {@code runLater} a cada 500 ms e loga atrasos acima de 200 ms) e um
 * resumo periódico de memória/threads; {@code -Dcactus.pdv.medicao.sair-apos=N} encerra o app após N segundos
 * (para medir sem operador).
 */
public final class MedicaoDesempenho {

    private static final Logger LOGGER = LoggerFactory.getLogger("desempenho");
    private static final long INICIO_JVM = ManagementFactory.getRuntimeMXBean().getStartTime();
    private static volatile long contextoProntoEm;

    private MedicaoDesempenho() {}

    public static void contextoPronto() {
        contextoProntoEm = System.currentTimeMillis();
        LOGGER.info("STARTUP contexto Spring pronto em {} ms desde o início da JVM", contextoProntoEm - INICIO_JVM);
    }

    public static void primeiraTelaVisivel() {
        long agora = System.currentTimeMillis();
        LOGGER.info("STARTUP primeira tela em {} ms desde a JVM ({} ms após o contexto)",
                agora - INICIO_JVM, contextoProntoEm == 0 ? -1 : agora - contextoProntoEm);
        Platform.runLater(() -> LOGGER.info("STARTUP {}", resumo()));
        if (Boolean.getBoolean("cactus.pdv.medicao")) {
            iniciarVigia();
        }
    }

    public static String resumo() {
        Runtime rt = Runtime.getRuntime();
        long usadoMb = (rt.totalMemory() - rt.freeMemory()) >> 20;
        Map<String, Integer> porGrupo = new TreeMap<>();
        Thread.getAllStackTraces().keySet().forEach(t -> porGrupo.merge(grupo(t.getName()), 1, Integer::sum));
        return "heap usado=" + usadoMb + " MB, reservado=" + (rt.totalMemory() >> 20) + " MB, máx=" + (rt.maxMemory() >> 20)
                + " MB; threads=" + Thread.getAllStackTraces().size() + " " + porGrupo;
    }

    private static String grupo(String nome) {
        String n = nome.toLowerCase();
        if (n.startsWith("hikari")) return "hikari";
        if (n.startsWith("javafx") || n.startsWith("quantum") || n.startsWith("prism")) return "javafx";
        if (n.startsWith("scheduling")) return "scheduling";
        if (n.startsWith("pool-") || n.contains("worker")) return "pool";
        if (n.contains("mysql") || n.contains("abandoned")) return "jdbc";
        return "outras";
    }

    private static void iniciarVigia() {
        Thread vigia = new Thread(() -> {
            long inicio = System.currentTimeMillis();
            long maxAtraso = 0;
            int ciclos = 0;
            long sairApos = Long.getLong("cactus.pdv.medicao.sair-apos", 0) * 1000;
            while (true) {
                long enviado = System.nanoTime();
                long[] rodou = {0};
                Platform.runLater(() -> rodou[0] = System.nanoTime());
                try {
                    Thread.sleep(500);
                } catch (InterruptedException e) {
                    return;
                }
                long atrasoMs = rodou[0] == 0 ? 500 : (rodou[0] - enviado) / 1_000_000;
                maxAtraso = Math.max(maxAtraso, atrasoMs);
                if (atrasoMs > 200) {
                    LOGGER.warn("UI THREAD parada/lenta: runLater atrasou {} ms", atrasoMs);
                }
                if (++ciclos % 20 == 0) {
                    LOGGER.info("MEDICAO {}; maior atraso da UI até agora={} ms", resumo(), maxAtraso);
                }
                if (sairApos > 0 && System.currentTimeMillis() - inicio > sairApos) {
                    LOGGER.info("MEDICAO final: {}; maior atraso da UI={} ms; encerrando", resumo(), maxAtraso);
                    Platform.exit();
                    return;
                }
            }
        }, "medicao-desempenho");
        vigia.setDaemon(true);
        vigia.start();
    }
}
