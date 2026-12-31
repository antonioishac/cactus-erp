package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.loja.entity.PagamentoPedido;
import br.com.cactusdigital.erp.loja.entity.SituacaoPagamento;
import br.com.cactusdigital.erp.loja.exception.LojaVirtualErrorCode;
import br.com.cactusdigital.erp.loja.gateway.GatewayPagamento;
import br.com.cactusdigital.erp.loja.repository.PagamentoPedidoRepository;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.HttpClientErrorException;

/**
 * Chama o gateway de reembolso sem transação aberta. A operação (cancelar, devolver, conciliar...) roda numa transação;
 * ao precisar devolver dinheiro ainda não confirmado, é desfeita, o gateway é chamado e ela roda de novo, encontrando o
 * reembolso confirmado. A linha em {@code reembolso_gateway} impede reembolsar duas vezes: quem repete depois de uma
 * queda ou falha reaproveita a confirmação ou reenvia com a mesma chave de idempotência.
 */
@Slf4j
@Component
public class ReembolsoGateway {

    private static final String ENVIANDO = "ENVIANDO";
    private static final String CONFIRMADO = "CONFIRMADO";
    private static final String FALHOU = "FALHOU";
    private static final String APLICADO = "APLICADO";
    /** Acima disso um envio sem resposta gravada é dado como interrompido (o gateway responde em segundos). */
    private static final Duration ABANDONADO = Duration.ofMinutes(2);
    private static final int MAXIMO_REEMBOLSOS_POR_OPERACAO = 20;

    private final PagamentoPedidoRepository repository;
    private final JdbcTemplate jdbc;
    private final PlatformTransactionManager gerenciadorTransacao;
    private final Map<String, GatewayPagamento> gateways;

    public ReembolsoGateway(PagamentoPedidoRepository repository, JdbcTemplate jdbc,
            PlatformTransactionManager gerenciadorTransacao, List<GatewayPagamento> gateways) {
        this.repository = repository;
        this.jdbc = jdbc;
        this.gerenciadorTransacao = gerenciadorTransacao;
        this.gateways = gateways.stream().collect(Collectors.toMap(GatewayPagamento::nome, Function.identity()));
    }

    /** Roda a operação em transação, fazendo fora dela os reembolsos que ela pedir. Já em transação, só delega. */
    public <T> T executar(Supplier<T> operacao) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            return operacao.get();
        }
        TransactionTemplate transacao = new TransactionTemplate(gerenciadorTransacao);
        for (int i = 0; i <= MAXIMO_REEMBOLSOS_POR_OPERACAO; i++) {
            try {
                return transacao.execute(s -> operacao.get());
            } catch (Pendente pendente) {
                enviar(pendente);
            }
        }
        throw new BusinessException(LojaVirtualErrorCode.PAGAMENTO_REEMBOLSO_FALHOU);
    }

    /** Dentro da transação: consome o reembolso já confirmado pelo gateway ou pede que seja feito. */
    void exigirConfirmado(PagamentoPedido pagamento, BigDecimal valor) {
        BigDecimal ja = pagamento.getValorReembolsado();
        int consumido = jdbc.update("""
                UPDATE reembolso_gateway SET situacao = ?, atualizado_em = ?
                WHERE pagamento_id = ? AND ja_reembolsado = ? AND valor = ? AND situacao = ?
                """, APLICADO, Timestamp.from(Instant.now()), pagamento.getId(), ja, valor, CONFIRMADO);
        if (consumido == 0) {
            throw new Pendente(pagamento.getId(), ja, valor);
        }
    }

    /** O pedido não anda enquanto há dinheiro saindo (ou já devolvido e ainda não registrado). */
    void exigirSemReembolsoEmCurso(Long pedidoId) {
        Integer emCurso = jdbc.queryForObject(
                "SELECT COUNT(*) FROM reembolso_gateway WHERE pedido_id = ? AND situacao IN (?, ?)",
                Integer.class, pedidoId, ENVIANDO, CONFIRMADO);
        if (emCurso != null && emCurso > 0) {
            throw new ConflictException(LojaVirtualErrorCode.PAGAMENTO_REEMBOLSO_EM_CURSO);
        }
    }

    /** Converter em crédito exige que nada tenha ido (nem possa ter ido) ao gateway sem registro. */
    void exigirSemReembolsoPendente(Long pedidoId) {
        Integer pendentes = jdbc.queryForObject(
                "SELECT COUNT(*) FROM reembolso_gateway WHERE pedido_id = ? AND situacao <> ?",
                Integer.class, pedidoId, APLICADO);
        if (pendentes != null && pendentes > 0) {
            throw new ConflictException(LojaVirtualErrorCode.PAGAMENTO_REEMBOLSO_EM_CURSO);
        }
    }

    private void enviar(Pendente p) {
        TransactionTemplate transacao = new TransactionTemplate(gerenciadorTransacao);
        transacao.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        Envio envio = transacao.execute(s -> reservar(p));
        if (envio == null) {
            return;
        }
        try {
            envio.gateway().reembolsar(envio.referencia(), p.valor,
                    "refund-" + envio.referencia() + "-" + p.jaReembolsado.toPlainString() + "-" + p.valor.toPlainString());
        } catch (RuntimeException e) {
            log.error("Reembolso do pagamento {} falhou no gateway", p.pagamentoId, e);
            if (e instanceof HttpClientErrorException) {
                // recusa definitiva: nada saiu, a vaga fica livre para qualquer valor
                jdbc.update("DELETE FROM reembolso_gateway WHERE pagamento_id = ? AND ja_reembolsado = ?",
                        p.pagamentoId, p.jaReembolsado);
            } else {
                marcar(p, FALHOU); // pode ter saído: só o mesmo valor, com a mesma chave, pode ser reenviado
            }
            throw new BusinessException(LojaVirtualErrorCode.PAGAMENTO_REEMBOLSO_FALHOU);
        }
        marcar(p, CONFIRMADO);
    }

    private record Envio(GatewayPagamento gateway, String referencia) {
    }

    /** {@code null} quando não há o que enviar (já confirmado, ou o pagamento mudou e a operação deve recalcular). */
    private Envio reservar(Pendente p) {
        PagamentoPedido pagamento = repository.buscarParaAtualizarPorId(p.pagamentoId).orElseThrow();
        if (pagamento.getValorReembolsado().compareTo(p.jaReembolsado) != 0
                || pagamento.getSituacao() == SituacaoPagamento.REEMBOLSADO) {
            return null;
        }
        GatewayPagamento gateway = gateways.get(pagamento.getGateway());
        if (gateway == null) {
            throw new BusinessException(LojaVirtualErrorCode.PAGAMENTO_REEMBOLSO_FALHOU);
        }
        Instant agora = Instant.now();
        var existente = jdbc.query(
                "SELECT valor, situacao, atualizado_em FROM reembolso_gateway WHERE pagamento_id = ? AND ja_reembolsado = ?",
                (rs, n) -> new Linha(rs.getBigDecimal(1), rs.getString(2), rs.getTimestamp(3).toInstant()),
                p.pagamentoId, p.jaReembolsado);
        if (existente.isEmpty()) {
            jdbc.update("""
                    INSERT INTO reembolso_gateway (pagamento_id, pedido_id, ja_reembolsado, valor, situacao, atualizado_em)
                    VALUES (?, ?, ?, ?, ?, ?)
                    """, p.pagamentoId, pagamento.getPedidoId(), p.jaReembolsado, p.valor, ENVIANDO, Timestamp.from(agora));
        } else {
            Linha linha = existente.get(0);
            boolean emVoo = ENVIANDO.equals(linha.situacao()) && linha.atualizadoEm().isAfter(agora.minus(ABANDONADO));
            if (linha.valor().compareTo(p.valor) != 0 || emVoo || APLICADO.equals(linha.situacao())) {
                throw new ConflictException(LojaVirtualErrorCode.PAGAMENTO_REEMBOLSO_EM_CURSO);
            }
            if (CONFIRMADO.equals(linha.situacao())) {
                return null;
            }
            marcar(p, ENVIANDO);
        }
        return new Envio(gateway, pagamento.getReferenciaExterna());
    }

    private record Linha(BigDecimal valor, String situacao, Instant atualizadoEm) {
    }

    private void marcar(Pendente p, String situacao) {
        jdbc.update("UPDATE reembolso_gateway SET situacao = ?, atualizado_em = ? WHERE pagamento_id = ? AND ja_reembolsado = ?",
                situacao, Timestamp.from(Instant.now()), p.pagamentoId, p.jaReembolsado);
    }

    /** Desfaz a transação da operação para o gateway ser chamado fora dela. */
    private static final class Pendente extends RuntimeException {
        private final Long pagamentoId;
        private final BigDecimal jaReembolsado;
        private final BigDecimal valor;

        private Pendente(Long pagamentoId, BigDecimal jaReembolsado, BigDecimal valor) {
            super("Reembolso do pagamento " + pagamentoId + " ainda não enviado ao gateway", null, false, false);
            this.pagamentoId = pagamentoId;
            this.jaReembolsado = jaReembolsado;
            this.valor = valor;
        }
    }
}
