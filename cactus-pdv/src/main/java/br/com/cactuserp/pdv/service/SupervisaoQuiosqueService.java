package br.com.cactuserp.pdv.service;

import br.com.cactuserp.pdv.config.log.MascaraDados;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;

/**
 * Fila ao vivo de pedidos de liberação do autoatendimento ({@code PDV_PEDIDO_ASSISTENCIA}): o quiosque pede, um
 * terminal de atendimento que usa o mesmo banco responde. Sem o registro, a liberação presencial continua funcionando.
 */
@Service
public class SupervisaoQuiosqueService {

    private static final Logger LOGGER = LoggerFactory.getLogger(SupervisaoQuiosqueService.class);
    /** Pedido mais velho que isto ficou órfão (quiosque desligado no meio) e some da fila. */
    static final int VALIDADE_MINUTOS = 10;

    public record Pedido(long id, LocalDateTime pedidoEm, String caixa, String motivo) {}

    public record Resposta(boolean liberado, String atendente) {}

    private final JdbcTemplate jdbc;

    public SupervisaoQuiosqueService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** @return id do pedido, ou vazio se não deu para registrar. */
    public Optional<Long> pedir(String caixa, String motivo) {
        String texto = MascaraDados.aplicar(motivo == null ? "-" : motivo);
        Timestamp agora = Timestamp.valueOf(LocalDateTime.now());
        try {
            var chave = new GeneratedKeyHolder();
            jdbc.update(con -> {
                PreparedStatement ps = con.prepareStatement("INSERT INTO PDV_PEDIDO_ASSISTENCIA "
                        + "(DATA_PEDIDO, CAIXA, TIPO, MOTIVO) VALUES (?,?,?,?)", Statement.RETURN_GENERATED_KEYS);
                ps.setTimestamp(1, agora);
                ps.setString(2, caixa);
                ps.setString(3, IntervencaoService.classificar(motivo));
                ps.setString(4, texto.length() <= 300 ? texto : texto.substring(0, 300));
                return ps;
            }, chave);
            return Optional.ofNullable(chave.getKey()).map(Number::longValue);
        } catch (RuntimeException e) {
            LOGGER.warn("Pedido de assistência não registrado: {}", e.toString());
            return Optional.empty();
        }
    }

    public List<Pedido> pendentes() {
        return jdbc.query("SELECT ID, DATA_PEDIDO, CAIXA, MOTIVO FROM PDV_PEDIDO_ASSISTENCIA "
                        + "WHERE STATUS = 'P' AND DATA_PEDIDO >= ? ORDER BY ID",
                (rs, n) -> new Pedido(rs.getLong(1), rs.getTimestamp(2).toLocalDateTime(), rs.getString(3), rs.getString(4)),
                Timestamp.valueOf(LocalDateTime.now().minusMinutes(VALIDADE_MINUTOS)));
    }

    /** @return {@code false} se o pedido já tinha sido resolvido (no quiosque ou em outro terminal). */
    public boolean responder(long id, boolean liberar, String atendente) {
        return fechar(id, liberar ? "L" : "N", atendente);
    }

    /** O quiosque resolveu presencialmente ou desistiu: tira da fila. */
    public void encerrar(long id) {
        try {
            fechar(id, "X", null);
        } catch (RuntimeException e) {
            LOGGER.warn("Pedido de assistência {} não encerrado: {}", id, e.toString());
        }
    }

    public Optional<Resposta> resposta(long id) {
        try {
            return jdbc.query("SELECT STATUS, ATENDENTE FROM PDV_PEDIDO_ASSISTENCIA WHERE ID = ? AND STATUS IN ('L','N')",
                    (rs, n) -> new Resposta("L".equals(rs.getString(1)), rs.getString(2)), id).stream().findFirst();
        } catch (RuntimeException e) {
            LOGGER.debug("Resposta do pedido {} indisponível: {}", id, e.toString());
            return Optional.empty();
        }
    }

    private boolean fechar(long id, String status, String atendente) {
        return jdbc.update("UPDATE PDV_PEDIDO_ASSISTENCIA SET STATUS = ?, ATENDENTE = ?, DATA_RESPOSTA = ? "
                + "WHERE ID = ? AND STATUS = 'P'", status, atendente, Timestamp.valueOf(LocalDateTime.now()), id) == 1;
    }
}
