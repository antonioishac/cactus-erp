package br.com.cactusdigital.erp.common.outbox;

import br.com.cactusdigital.erp.common.rest.PageResponse;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Tabela {@code outbox_contabil} de cada serviço de origem. JDBC, e não entidade JPA, para não exigir a tabela nos
 * serviços que não contabilizam; o JdbcTemplate participa da transação JPA em curso.
 */
@Component
@ConditionalOnProperty("cactus.outbox-contabil.ativo")
@RequiredArgsConstructor
public class OutboxContabilRepositorio {

    private static final String COLUNAS = "id, operacao, empresa_id, evento, origem_id, situacao, tentativas, "
            + "proxima_tentativa, ultimo_erro, criado_em, enviado_em";

    private final JdbcTemplate jdbc;

    record Mensagem(long id, OperacaoContabil operacao, String corpo, int tentativas) {
    }

    void inserir(OperacaoContabil operacao, Long empresaId, String evento, Long origemId, String corpo) {
        Timestamp agora = Timestamp.from(Instant.now());
        jdbc.update("INSERT INTO outbox_contabil (operacao, empresa_id, evento, origem_id, corpo, situacao, "
                + "tentativas, proxima_tentativa, criado_em) VALUES (?, ?, ?, ?, ?, 'PENDENTE', 0, ?, ?)",
                operacao.name(), empresaId, evento, origemId, corpo, agora, agora);
    }

    /** Vencidas, sem outra pendente mais antiga do mesmo fato (o estorno nunca passa na frente do lançamento). */
    List<Mensagem> vencidas(int limite) {
        return jdbc.query("SELECT o.id, o.operacao, o.corpo, o.tentativas FROM outbox_contabil o "
                + "WHERE o.situacao = 'PENDENTE' AND o.proxima_tentativa <= ? AND NOT EXISTS "
                + "(SELECT 1 FROM outbox_contabil a WHERE a.empresa_id = o.empresa_id AND a.evento = o.evento "
                + "AND a.origem_id = o.origem_id AND a.situacao = 'PENDENTE' AND a.id < o.id) "
                + "ORDER BY o.proxima_tentativa, o.id LIMIT ?",
                (rs, i) -> new Mensagem(rs.getLong(1), OperacaoContabil.valueOf(rs.getString(2)), rs.getString(3),
                        rs.getInt(4)),
                Timestamp.from(Instant.now()), limite);
    }

    void concluir(long id, SituacaoEnvio situacao, String detalhe) {
        jdbc.update("UPDATE outbox_contabil SET situacao = ?, tentativas = tentativas + 1, ultimo_erro = ?, "
                + "enviado_em = ? WHERE id = ?", situacao.name(), cortar(detalhe), Timestamp.from(Instant.now()), id);
    }

    void adiar(long id, Instant proxima, String erro) {
        jdbc.update("UPDATE outbox_contabil SET tentativas = tentativas + 1, ultimo_erro = ?, proxima_tentativa = ? "
                + "WHERE id = ?", cortar(erro), Timestamp.from(proxima), id);
    }

    /** Devolve à fila o que foi recusado (ou antecipa o que espera o próximo horário). */
    void reabrir(long id) {
        jdbc.update("UPDATE outbox_contabil SET situacao = 'PENDENTE', tentativas = 0, proxima_tentativa = ?, "
                + "enviado_em = NULL WHERE id = ? AND situacao <> 'ENVIADO'", Timestamp.from(Instant.now()), id);
    }

    /** Apaga um lote de entregues antigas; pendentes e recusadas ficam. Devolve quantas saíram. */
    int expurgarEnviadas(Instant antesDe, int limite) {
        return jdbc.update("DELETE FROM outbox_contabil WHERE situacao = 'ENVIADO' AND enviado_em < ? LIMIT ?",
                Timestamp.from(antesDe), limite);
    }

    Optional<EnvioContabilResponse> buscar(long id) {
        return jdbc.query("SELECT " + COLUNAS + " FROM outbox_contabil WHERE id = ?", (rs, i) -> resposta(rs), id)
                .stream().findFirst();
    }

    PageResponse<EnvioContabilResponse> listar(Long empresaId, SituacaoEnvio situacao, int pagina, int tamanho) {
        String onde = " FROM outbox_contabil WHERE empresa_id = ?";
        List<Object> parametros = new ArrayList<>(List.of(empresaId));
        if (situacao != null) {
            onde += " AND situacao = ?";
            parametros.add(situacao.name());
        }
        long total = jdbc.queryForObject("SELECT COUNT(*)" + onde, Long.class, parametros.toArray());
        PageRequest pageable = PageRequest.of(Math.max(pagina, 0), Math.clamp(tamanho, 1, 200));
        parametros.add(pageable.getPageSize());
        parametros.add(pageable.getOffset());
        List<EnvioContabilResponse> itens = jdbc.query("SELECT " + COLUNAS + onde + " ORDER BY id DESC LIMIT ? OFFSET ?",
                (rs, i) -> resposta(rs), parametros.toArray());
        return PageResponse.of(new PageImpl<>(itens, pageable, total));
    }

    private static EnvioContabilResponse resposta(ResultSet rs) throws SQLException {
        return new EnvioContabilResponse(rs.getLong("id"), OperacaoContabil.valueOf(rs.getString("operacao")),
                rs.getLong("empresa_id"), rs.getString("evento"), rs.getLong("origem_id"),
                SituacaoEnvio.valueOf(rs.getString("situacao")), rs.getInt("tentativas"),
                instante(rs.getTimestamp("proxima_tentativa")), rs.getString("ultimo_erro"),
                instante(rs.getTimestamp("criado_em")), instante(rs.getTimestamp("enviado_em")));
    }

    private static Instant instante(Timestamp valor) {
        return valor == null ? null : valor.toInstant();
    }

    private static String cortar(String texto) {
        return texto == null || texto.length() <= 500 ? texto : texto.substring(0, 500);
    }
}
