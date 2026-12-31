package br.com.cactusdigital.erp.producao.service;

import br.com.cactusdigital.erp.common.agendamento.TarefaUnica;
import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.producao.client.EstoqueMovimentos;
import br.com.cactusdigital.erp.producao.entity.TipoFicha;
import br.com.cactusdigital.erp.producao.repository.FichaTecnicaRepository;
import java.math.RoundingMode;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Envia ao estoque a composição de venda de um produto (o que a venda usa para baixar os insumos), sempre fora de
 * transação. A pendência é gravada junto com a ficha e só sai depois de o estoque confirmar; o envio substitui a
 * composição inteira, então repetir é seguro.
 */
@Slf4j
@Component
@EnableScheduling
@RequiredArgsConstructor
public class PublicadorComposicao {

    private final FichaTecnicaRepository repository;
    private final EstoqueMovimentos estoque;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transacao;

    private record Pendente(Long empresaId, Long produtoId) {
    }

    /** Na transação que altera a ficha. */
    void marcar(Long empresaId, Long produtoId) {
        jdbc.update("""
                INSERT INTO composicao_pendente (empresa_id, produto_id, token) VALUES (?, ?, ?)
                ON DUPLICATE KEY UPDATE token = VALUES(token)""", empresaId, produtoId, UUID.randomUUID().toString());
    }

    /** Depois do commit da ficha: a falha não desfaz o cadastro, o reenvio fica agendado. */
    void publicarOuAgendar(Long empresaId, Long produtoId) {
        try {
            publicar(empresaId, produtoId);
        } catch (RuntimeException e) {
            log.warn("Composição do produto {} ficou pendente de envio ao estoque: {}", produtoId, e.getMessage());
        }
    }

    void publicar(Long empresaId, Long produtoId) {
        for (int tentativa = 0; tentativa < 3; tentativa++) {
            String token = jdbc.query("SELECT token FROM composicao_pendente WHERE empresa_id = ? AND produto_id = ?",
                    rs -> rs.next() ? rs.getString(1) : null, empresaId, produtoId);
            try {
                estoque.publicarComposicao(composicao(empresaId, produtoId));
            } catch (RuntimeException falha) {
                marcar(empresaId, produtoId);
                throw falha;
            }
            if (token == null || jdbc.update(
                    "DELETE FROM composicao_pendente WHERE empresa_id = ? AND produto_id = ? AND token = ?",
                    empresaId, produtoId, token) == 1) {
                return;
            }
            // a ficha mudou durante o envio: o que chegou pode ser o estado antigo
        }
        marcar(empresaId, produtoId);
    }

    @Scheduled(fixedDelayString = "${cactus.producao.composicao.reenvio-ms:60000}",
            initialDelayString = "${cactus.producao.composicao.reenvio-ms:60000}")
    @TarefaUnica("composicao-pendente")
    public void reenviarPendentes() {
        jdbc.query("SELECT empresa_id, produto_id FROM composicao_pendente",
                        (rs, i) -> new Pendente(rs.getLong(1), rs.getLong(2)))
                .forEach(p -> publicarOuAgendar(p.empresaId(), p.produtoId()));
    }

    private EstoqueMovimentos.Composicao composicao(Long empresaId, Long produtoId) {
        List<EstoqueMovimentos.ItemComposicao> itens = transacao.execute(status -> repository
                .buscar(empresaId, produtoId, TipoFicha.MONTAGEM_VENDA, Situacao.ATIVO, null, Pageable.unpaged())
                .stream()
                .flatMap(f -> f.getItens().stream().map(i -> new EstoqueMovimentos.ItemComposicao(i.getProdutoId(),
                        i.consumoBruto().divide(f.getRendimento(), 9, RoundingMode.HALF_UP),
                        f.getVersao(), f.getVigenciaInicio(), f.getVigenciaFim())))
                .toList());
        return new EstoqueMovimentos.Composicao(empresaId, produtoId, itens);
    }
}
