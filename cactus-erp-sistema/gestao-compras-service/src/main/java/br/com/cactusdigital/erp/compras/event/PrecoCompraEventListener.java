package br.com.cactusdigital.erp.compras.event;

import br.com.cactusdigital.erp.compras.client.CadastroClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/** Best-effort: o custo médio já está no estoque; falha aqui não derruba a entrada. */
@Slf4j
@Component
@RequiredArgsConstructor
public class PrecoCompraEventListener {

    private final CadastroClient client;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void aoAtualizar(PrecoCompraAtualizadoEvent event) {
        try {
            client.atualizarPrecoCompra(event.produtoId(), event.valorCompra(), event.valorCusto());
        } catch (Exception ex) {
            log.warn("Preço de compra do produto {} não atualizado no cadastro: {}", event.produtoId(), ex.toString());
        }
    }
}
