package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.loja.entity.SituacaoWebhook;
import br.com.cactusdigital.erp.loja.entity.WebhookPagamento;
import br.com.cactusdigital.erp.loja.repository.WebhookPagamentoRepository;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Grava o rastro do webhook em transação PRÓPRIA: sobrevive mesmo quando o processamento falha e desfaz a dele. */
@Service
@RequiredArgsConstructor
public class WebhookRegistroService {

    private final WebhookPagamentoRepository repository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Long registrar(String gateway, String corpo, boolean assinaturaValida) {
        return repository.save(WebhookPagamento.builder()
                .gateway(gateway)
                .corpo(corpo == null ? "" : corpo)
                .assinaturaValida(assinaturaValida)
                .situacao(assinaturaValida ? SituacaoWebhook.RECEBIDO : SituacaoWebhook.REJEITADO)
                .build()).getId();
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void concluir(Long id, SituacaoWebhook situacao, String referencia, String erro) {
        WebhookPagamento w = repository.findById(id).orElseThrow();
        w.setSituacao(situacao);
        if (referencia != null) {
            w.setReferenciaExterna(referencia);
        }
        w.setErro(erro == null ? null : erro.length() > 300 ? erro.substring(0, 300) : erro);
        w.setTentativas(w.getTentativas() + 1);
        w.setDataProcessamento(Instant.now());
    }
}
