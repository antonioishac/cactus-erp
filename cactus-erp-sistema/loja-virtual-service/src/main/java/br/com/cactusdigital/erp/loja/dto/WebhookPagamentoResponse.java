package br.com.cactusdigital.erp.loja.dto;

import br.com.cactusdigital.erp.loja.entity.SituacaoWebhook;
import java.time.Instant;

public record WebhookPagamentoResponse(
        Long id,
        String gateway,
        String referenciaExterna,
        boolean assinaturaValida,
        SituacaoWebhook situacao,
        String erro,
        int tentativas,
        Instant dataCriacao,
        Instant dataProcessamento) {
}
