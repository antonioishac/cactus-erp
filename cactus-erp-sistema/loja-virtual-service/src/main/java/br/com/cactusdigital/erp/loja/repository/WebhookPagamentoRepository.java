package br.com.cactusdigital.erp.loja.repository;

import br.com.cactusdigital.erp.loja.entity.SituacaoWebhook;
import br.com.cactusdigital.erp.loja.entity.WebhookPagamento;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WebhookPagamentoRepository extends JpaRepository<WebhookPagamento, Long> {

    Page<WebhookPagamento> findBySituacao(SituacaoWebhook situacao, Pageable pageable);
}
