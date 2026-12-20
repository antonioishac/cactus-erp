package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.loja.dto.WebhookPagamentoResponse;
import br.com.cactusdigital.erp.loja.entity.SituacaoWebhook;
import br.com.cactusdigital.erp.loja.entity.WebhookPagamento;
import br.com.cactusdigital.erp.loja.exception.LojaVirtualErrorCode;
import br.com.cactusdigital.erp.loja.gateway.GatewayPagamento;
import br.com.cactusdigital.erp.loja.gateway.GatewayPagamento.EventoPagamento;
import br.com.cactusdigital.erp.loja.gateway.GatewaysPagamento;
import br.com.cactusdigital.erp.loja.gateway.WebhookRequest;
import br.com.cactusdigital.erp.loja.repository.WebhookPagamentoRepository;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Entrada dos webhooks de pagamento: confere a assinatura (HMAC no simulador), registra o corpo bruto — também o
 * rejeitado — e manda aplicar. Falha ao aplicar deixa o registro em ERRO e pode ser reprocessada pelo lojista. Esta
 * classe não é transacional de propósito: o registro precisa ser gravado mesmo quando o processamento reverte.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WebhookPagamentoService {

    private final GatewaysPagamento gateways;
    private final WebhookRegistroService registro;
    private final ConciliacaoPagamentoService conciliacao;
    private final WebhookPagamentoRepository repository;

    public void receber(String nomeGateway, WebhookRequest requisicao) {
        GatewayPagamento gateway = gateways.por(nomeGateway);
        boolean valida = gateway.assinaturaValida(requisicao);
        Long id = registro.registrar(gateway.nome(), requisicao.corpo(), valida);
        if (!valida) {
            throw new BusinessException(LojaVirtualErrorCode.PAGAMENTO_ASSINATURA_INVALIDA);
        }
        aplicar(id, gateway, requisicao);
    }

    /** Reprocessa um webhook com assinatura já validada (ERRO ou IGNORADO); o corpo gravado é o original. */
    public WebhookPagamentoResponse reprocessar(Long id) {
        WebhookPagamento w = repository.findById(id).orElseThrow(() -> NotFoundException.of("Webhook de pagamento", id));
        if (!w.isAssinaturaValida()) {
            throw new BusinessException(LojaVirtualErrorCode.PAGAMENTO_ASSINATURA_INVALIDA,
                    "Webhook rejeitado por assinatura inválida não pode ser reprocessado");
        }
        GatewayPagamento gateway = gateways.por(w.getGateway());
        try {
            aplicar(id, gateway, new WebhookRequest(w.getCorpo(), Map.of(), Map.of()));
        } catch (RuntimeException e) {
            log.warn("Reprocessamento do webhook {} falhou: {}", id, e.getMessage());
        }
        return paraResposta(repository.findById(id).orElseThrow());
    }

    @Transactional(readOnly = true)
    public Page<WebhookPagamentoResponse> listar(SituacaoWebhook situacao, Pageable pageable) {
        Page<WebhookPagamento> pagina = situacao == null ? repository.findAll(pageable) : repository.findBySituacao(situacao, pageable);
        return pagina.map(this::paraResposta);
    }

    private void aplicar(Long id, GatewayPagamento gateway, WebhookRequest requisicao) {
        EventoPagamento evento = gateway.interpretar(requisicao);
        if (evento == null) {
            registro.concluir(id, SituacaoWebhook.IGNORADO, null, "Evento ilegível ou de tipo não tratado");
            throw new BusinessException(LojaVirtualErrorCode.PAGAMENTO_EVENTO_INVALIDO);
        }
        try {
            conciliacao.aplicar(gateway.nome(), evento);
            registro.concluir(id, SituacaoWebhook.PROCESSADO, evento.referenciaExterna(), null);
        } catch (RuntimeException e) {
            registro.concluir(id, SituacaoWebhook.ERRO, evento.referenciaExterna(), e.getMessage());
            throw e;
        }
    }

    private WebhookPagamentoResponse paraResposta(WebhookPagamento w) {
        return new WebhookPagamentoResponse(w.getId(), w.getGateway(), w.getReferenciaExterna(), w.isAssinaturaValida(),
                w.getSituacao(), w.getErro(), w.getTentativas(), w.getDataCriacao(), w.getDataProcessamento());
    }
}
