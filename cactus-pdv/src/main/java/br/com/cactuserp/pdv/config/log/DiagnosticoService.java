package br.com.cactuserp.pdv.config.log;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Gera o "pacote de diagnóstico" que o cliente envia ao suporte: um .zip com os logs dos últimos dias, os incidentes
 * recentes ({@code PDV_INCIDENTE}), o estado da fila de sincronização e informações do ambiente. Nada de senha, token ou
 * dado pessoal: os logs já saem mascarados ({@link MascaraDados}) e o resumo de ambiente não lê credenciais.
 */
@Service
public class DiagnosticoService {

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
    private static final int DIAS_DE_LOG = 7;

    private final JdbcTemplate jdbc;
    private final String versao;
    private final br.com.cactuserp.pdv.service.fiscal.FiscalPdvProperties fiscal;

    public DiagnosticoService(JdbcTemplate jdbc, @Value("${cactus.pdv.versao:dev}") String versao,
                              br.com.cactuserp.pdv.service.fiscal.FiscalPdvProperties fiscal) {
        this.jdbc = jdbc;
        this.versao = versao;
        this.fiscal = fiscal;
    }

    public static Path pastaLogs() {
        String dir = System.getenv("CACTUS_PDV_LOG_DIR");
        return dir != null && !dir.isBlank() ? Paths.get(dir) : Paths.get(System.getProperty("user.home"), "CactusPDV", "logs");
    }

    public static Path pastaDiagnostico() {
        return Paths.get(System.getProperty("user.home"), "CactusPDV", "diagnostico");
    }

    /** @return o arquivo .zip gerado */
    public Path gerar() throws IOException {
        return gerar(pastaLogs(), pastaDiagnostico());
    }

    Path gerar(Path logs, Path destino) throws IOException {
        Files.createDirectories(destino);
        Path zip = destino.resolve("diagnostico-" + LocalDateTime.now().format(STAMP) + ".zip");
        try (OutputStream os = Files.newOutputStream(zip); ZipOutputStream out = new ZipOutputStream(os)) {
            escrever(out, "info.txt", info());
            escrever(out, "incidentes.txt", incidentes());
            escrever(out, "sincronizacao.txt", sincronizacao());
            if (Files.isDirectory(logs)) {
                long corte = System.currentTimeMillis() - DIAS_DE_LOG * 86_400_000L;
                try (Stream<Path> arquivos = Files.list(logs)) {
                    for (Path p : arquivos.filter(Files::isRegularFile).toList()) {
                        if (Files.getLastModifiedTime(p).toMillis() >= corte) {
                            out.putNextEntry(new ZipEntry("logs/" + p.getFileName()));
                            Files.copy(p, out);
                            out.closeEntry();
                        }
                    }
                }
            }
        }
        return zip;
    }

    private String info() {
        String host;
        try {
            host = java.net.InetAddress.getLocalHost().getHostName();
        } catch (Exception e) {
            host = "?";
        }
        return "Gerado em: " + LocalDateTime.now() + "\nVersão do PDV: " + versao + "\nComputador: " + host
                + "\nSistema: " + System.getProperty("os.name") + " " + System.getProperty("os.version")
                + "\nJava: " + System.getProperty("java.version") + "\nPasta de logs: " + pastaLogs() + "\n" + fiscalResumo();
    }

    /** Só o que o suporte precisa para saber se a NFC-e pode emitir: nunca caminho de arquivo nem senha. */
    private String fiscalResumo() {
        if (fiscal == null) {
            return "";
        }
        return "Certificado A1 configurado: " + (fiscal.certificado().configurado() ? "sim" : "NÃO")
                + "\nCadeia TLS homologação: " + (fiscal.cadeiaCertificados().homologacao() != null && fiscal.cadeiaCertificados().homologacao().configurado() ? "sim" : "NÃO")
                + "\nCadeia TLS produção: " + (fiscal.cadeiaCertificados().producao() != null && fiscal.cadeiaCertificados().producao().configurado() ? "sim" : "NÃO")
                + "\nProdução liberada neste terminal: " + (fiscal.permitirProducao() ? "sim" : "não") + "\n";
    }

    private String incidentes() {
        StringBuilder sb = new StringBuilder("Incidentes dos últimos " + DIAS_DE_LOG + " dias (mais recentes primeiro)\n\n");
        try {
            List<Map<String, Object>> linhas = jdbc.queryForList("SELECT CODIGO, DATA_HORA, NIVEL, MODULO, MENSAGEM, OPERADOR, CAIXA, "
                    + "VERSAO, SITUACAO, DETALHE FROM PDV_INCIDENTE WHERE DATA_HORA >= ? ORDER BY DATA_HORA DESC LIMIT 500",
                    java.sql.Timestamp.valueOf(LocalDate.now().minusDays(DIAS_DE_LOG).atStartOfDay()));
            for (Map<String, Object> l : linhas) {
                sb.append(l.get("CODIGO")).append(" | ").append(l.get("DATA_HORA")).append(" | ").append(l.get("NIVEL")).append(" | ")
                        .append(l.get("MODULO")).append(" | cx=").append(l.get("CAIXA")).append(" op=").append(l.get("OPERADOR"))
                        .append("\n  ").append(l.get("MENSAGEM")).append('\n');
                if (l.get("DETALHE") != null) {
                    sb.append(l.get("DETALHE")).append('\n');
                }
                sb.append('\n');
            }
            if (linhas.isEmpty()) {
                sb.append("(nenhum)\n");
            }
        } catch (RuntimeException e) {
            sb.append("Não foi possível ler PDV_INCIDENTE: ").append(e.getMessage()).append('\n');
        }
        return MascaraDados.aplicar(sb.toString());
    }

    private String sincronizacao() {
        StringBuilder sb = new StringBuilder("Fila de sincronização PDV -> ERP (por tipo e status)\n\n");
        try {
            for (Map<String, Object> l : jdbc.queryForList(
                    "SELECT TIPO_REGISTRO, STATUS, COUNT(*) QTD FROM SINCRONIZACAO_ENVIO GROUP BY TIPO_REGISTRO, STATUS")) {
                sb.append(l.get("TIPO_REGISTRO")).append(" | ").append(l.get("STATUS")).append(" | ").append(l.get("QTD")).append('\n');
            }
        } catch (RuntimeException e) {
            sb.append("Não foi possível ler a fila: ").append(e.getMessage()).append('\n');
        }
        return sb.toString();
    }

    private static void escrever(ZipOutputStream out, String nome, String texto) throws IOException {
        out.putNextEntry(new ZipEntry(nome));
        out.write(texto.getBytes(StandardCharsets.UTF_8));
        out.closeEntry();
    }
}
