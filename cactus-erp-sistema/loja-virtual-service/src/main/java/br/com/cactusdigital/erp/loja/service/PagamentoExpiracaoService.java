package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.agendamento.TarefaUnica;
import br.com.cactusdigital.erp.loja.entity.SituacaoPagamento;
import br.com.cactusdigital.erp.loja.repository.PagamentoPedidoRepository;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Expira PIX e boletos vencidos: o pagamento vira {@code EXPIRADO}, o comprador pode gerar outro (ou trocar de forma) e
 * a reserva de estoque continua valendo até o TTL do pedido ({@code PedidoExpiracaoService}, que espera o título vencer). Um aviso tardio do banco
 * ainda é aceito ({@code EXPIRADO → APROVADO}) e o pedido, se já cancelado, é reembolsado.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PagamentoExpiracaoService {

    @org.springframework.beans.factory.annotation.Autowired
    private PushService pushService;

    private final PagamentoPedidoRepository repository;
    private final TransactionTemplate transacao;

    @TarefaUnica("pagamento-expiracao")
    @Scheduled(cron = "${cactus.loja.pagamento.expiracao-cron:0 * * * * *}")
    public int expirarVencidos() {
        List<Long> ids = repository.idsVencidos(Instant.now());
        int expirados = 0;
        for (Long id : ids) {
            Boolean ok = transacao.execute(status -> expirar(id));
            if (Boolean.TRUE.equals(ok)) {
                expirados++;
            }
        }
        return expirados;
    }

    boolean expirar(Long id) {
        return repository.buscarParaAtualizarPorId(id)
                .filter(p -> p.getSituacao() == SituacaoPagamento.PENDENTE && p.getExpiraEm() != null
                        && p.getExpiraEm().isBefore(Instant.now()))
                .map(p -> {
                    p.transitar(SituacaoPagamento.EXPIRADO);
                    pushService.pagamento(p);
                    log.info("Pagamento {} (pedido {}) expirou", p.getId(), p.getPedidoId());
                    return true;
                }).orElse(false);
    }
}
