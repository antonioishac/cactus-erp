package br.com.cactuserp.pdv.service;

import br.com.cactuserp.pdv.config.log.ContextoLog;
import br.com.cactuserp.pdv.config.log.MascaraDados;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.LocalDateTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Rastro das liberações pedidas ao atendente no autoatendimento ({@code PDV_INTERVENCAO}): quando, por quê, quanto o cliente
 * esperou e quem liberou. Nunca derruba a venda: se o banco falhar, só avisa no log.
 */
@Service
public class IntervencaoService {

    private static final Logger LOGGER = LoggerFactory.getLogger(IntervencaoService.class);

    private final JdbcTemplate jdbc;

    public IntervencaoService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Classifica o motivo mostrado ao cliente em um tipo estável para relatório. */
    public static String classificar(String motivo) {
        String m = motivo == null ? "" : motivo.toLowerCase();
        if (m.contains("idade")) {
            return "IDADE";
        }
        if (m.startsWith("remover")) {
            return "REMOVER_ITEM";
        }
        if (m.contains("cancelar")) {
            return "CANCELAR_COMPRA";
        }
        if (m.startsWith("sair")) {
            return "SAIR_MODO";
        }
        return "OUTRO";
    }

    /** @param liberador login de quem liberou; {@code null} quando a liberação foi negada ou cancelada. */
    public void registrar(String motivo, LocalDateTime solicitadoEm, String liberador) {
        LocalDateTime agora = LocalDateTime.now();
        try {
            jdbc.update("INSERT INTO PDV_INTERVENCAO (DATA_SOLICITACAO, DATA_RESOLUCAO, TIPO, MOTIVO, RESULTADO, "
                            + "OPERADOR_LIBERADOR, CAIXA, ID_PDV_VENDA_CABECALHO, TEMPO_ESPERA_MS) VALUES (?,?,?,?,?,?,?,?,?)",
                    Timestamp.valueOf(solicitadoEm), Timestamp.valueOf(agora), classificar(motivo),
                    MascaraDados.aplicar(motivo == null ? "-" : motivo), liberador == null ? "N" : "L", liberador,
                    nulo(ContextoLog.caixa()), cupom(), Duration.between(solicitadoEm, agora).toMillis());
        } catch (RuntimeException e) {
            LOGGER.warn("Intervenção não gravada em PDV_INTERVENCAO: {}", e.toString());
        }
    }

    private static String nulo(String v) {
        return v == null || "-".equals(v) ? null : v;
    }

    private static Long cupom() {
        try {
            return "-".equals(ContextoLog.cupom()) ? null : Long.valueOf(ContextoLog.cupom());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
