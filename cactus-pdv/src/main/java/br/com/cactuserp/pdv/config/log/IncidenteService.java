package br.com.cactuserp.pdv.config.log;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Registro de incidentes do PDV: toda falha que o operador pode ter visto (ou que deixou algo por fazer, como estoque não
 * baixado) ganha um <b>código de protocolo</b> ({@code PDV-20261218-7F3A2C}) que aparece na tela, no log
 * ({@code pdv-erro.log}) e na tabela {@code PDV_INCIDENTE}. O cliente só precisa ler o código; o suporte acha a ocorrência
 * com contexto (caixa, operador, cupom, versão) e a pilha, sem depender de memória nem de print.
 *
 * <p>Nunca derruba quem chama: se o banco falhar, o incidente continua no arquivo de log. Mensagem e pilha passam por
 * {@link MascaraDados} antes de qualquer gravação.
 */
@Service
public class IncidenteService {

    private static final Logger LOGGER = LoggerFactory.getLogger(IncidenteService.class);
    private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final SecureRandom SORTEIO = new SecureRandom();
    private static volatile IncidenteService instancia;

    private final JdbcTemplate jdbc;
    private final String versao;

    public IncidenteService(JdbcTemplate jdbc, @Value("${cactus.pdv.versao:dev}") String versao) {
        this.jdbc = jdbc;
        this.versao = versao;
        instancia = this;
    }

    /** Para código que não é bean (telas, utilitários). Devolve {@code null}-safe: sem Spring ainda, só loga. */
    public static String registrarEstatico(String modulo, String mensagem, Throwable erro) {
        IncidenteService s = instancia;
        if (s == null) {
            String codigo = novoCodigo();
            LOGGER.error("[{}] {} - {}", codigo, modulo, mensagem, erro);
            return codigo;
        }
        return s.registrar(modulo, mensagem, erro);
    }

    public static String alertaEstatico(String modulo, String mensagem, Throwable erro, Long idMovimento, Long idCupom) {
        IncidenteService s = instancia;
        if (s == null) {
            String codigo = novoCodigo();
            LOGGER.warn("[{}] {} - {}", codigo, modulo, mensagem, erro);
            return codigo;
        }
        return s.registrarAlerta(modulo, mensagem, erro, idMovimento, idCupom);
    }

    /**
     * Registra um erro. @return o código de protocolo para mostrar ao operador.
     */
    public String registrar(String modulo, String mensagem, Throwable erro) {
        return registrar("ERRO", modulo, mensagem, erro, null, null);
    }

    /** Falha que não interrompeu o operador mas deixou pendência (ex.: venda paga e estoque não baixado). */
    public String registrarAlerta(String modulo, String mensagem, Throwable erro, Long idMovimento, Long idCupom) {
        return registrar("ALERTA", modulo, mensagem, erro, idMovimento, idCupom);
    }

    public String registrar(String nivel, String modulo, String mensagem, Throwable erro, Long idMovimento, Long idCupom) {
        String codigo = novoCodigo();
        String texto = MascaraDados.aplicar(mensagem == null ? "(sem mensagem)" : mensagem);
        if ("ALERTA".equals(nivel)) {
            LOGGER.warn("[{}] {} - {}", codigo, modulo, texto, erro);
        } else {
            LOGGER.error("[{}] {} - {}", codigo, modulo, texto, erro);
        }
        try {
            jdbc.update("INSERT INTO PDV_INCIDENTE (CODIGO, DATA_HORA, NIVEL, MODULO, MENSAGEM, DETALHE, ID_PDV_MOVIMENTO, "
                            + "ID_PDV_VENDA_CABECALHO, OPERADOR, CAIXA, DISPOSITIVO, VERSAO) VALUES (?,?,?,?,?,?,?,?,?,?,?,?)",
                    codigo, java.sql.Timestamp.valueOf(LocalDateTime.now()), nivel, corta(modulo, 60), corta(texto, 500),
                    pilha(erro), idMovimento, idCupom != null ? idCupom : cupomAtual(), valorOuNulo(ContextoLog.operador()),
                    valorOuNulo(ContextoLog.caixa()), hostname(), versao);
        } catch (RuntimeException falhaDeGravacao) {
            LOGGER.warn("Incidente {} ficou só no arquivo de log (não gravou em PDV_INCIDENTE): {}", codigo, falhaDeGravacao.toString());
        }
        return codigo;
    }

    static String novoCodigo() {
        return "PDV-" + LocalDateTime.now().format(DIA) + "-" + String.format("%06X", SORTEIO.nextInt(0x1000000));
    }

    private static String pilha(Throwable erro) {
        if (erro == null) {
            return null;
        }
        StringWriter sw = new StringWriter();
        erro.printStackTrace(new PrintWriter(sw));
        String texto = MascaraDados.aplicar(sw.toString());
        return texto.length() > 6000 ? texto.substring(0, 6000) + "\n... (cortada)" : texto;
    }

    private static String corta(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }

    private static String valorOuNulo(String v) {
        return "-".equals(v) ? null : v;
    }

    private static Long cupomAtual() {
        try {
            return "-".equals(ContextoLog.cupom()) ? null : Long.valueOf(ContextoLog.cupom());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String hostname() {
        try {
            return java.net.InetAddress.getLocalHost().getHostName();
        } catch (Exception e) {
            return null;
        }
    }
}
