package br.com.cactuserp.pdv.service.autorizacao;

import br.com.cactuserp.pdv.config.log.ContextoLog;
import br.com.cactuserp.pdv.config.log.MascaraDados;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.LocalDateTime;

/** Grava em {@code PDV_AUTORIZACAO_GERENCIAL} cada tentativa de autorização. Nunca derruba a operação: falha só no log. */
@Component
public class AutorizacaoAuditoria {

    private static final Logger LOGGER = LoggerFactory.getLogger(AutorizacaoAuditoria.class);

    private final JdbcTemplate jdbc;

    public AutorizacaoAuditoria(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Transação própria: quem chama pode estar numa transação somente-leitura (ex.: {@code LoginService}), onde o INSERT
     * falharia com "Connection is read-only" — bug real pego na validação em janela.
     *
     * @param resultado A autorizada | N negada | B bloqueada; o código do crachá NUNCA entra aqui. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void registrar(String acao, MetodoAutorizacao metodo, char resultado, String motivoNegacao,
                          Long idAutorizador, String loginAutorizador) {
        try {
            jdbc.update("INSERT INTO PDV_AUTORIZACAO_GERENCIAL (DATA_HORA, ACAO, METODO, RESULTADO, MOTIVO_NEGACAO, "
                            + "ID_OPERADOR_AUTORIZADOR, LOGIN_AUTORIZADOR, OPERADOR_SOLICITANTE, CAIXA, ID_PDV_VENDA_CABECALHO) "
                            + "VALUES (?,?,?,?,?,?,?,?,?,?)",
                    Timestamp.valueOf(LocalDateTime.now()), limitar(MascaraDados.aplicar(acao == null ? "-" : acao), 300),
                    metodo.name(), String.valueOf(resultado), limitar(motivoNegacao, 120), idAutorizador,
                    limitar(loginAutorizador, 60), nulo(ContextoLog.operador()), nulo(ContextoLog.caixa()), cupom());
        } catch (RuntimeException e) {
            LOGGER.warn("Autorização não gravada em PDV_AUTORIZACAO_GERENCIAL: {}", e.toString());
        }
    }

    private static String limitar(String v, int max) {
        return v == null ? null : v.length() <= max ? v : v.substring(0, max);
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
