package br.com.cactusdigital.erp.fiscal.service;

import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.fiscal.client.IntegracaoVendaClient;
import br.com.cactusdigital.erp.fiscal.dto.NotaFiscalEletronicaResponse;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalEletronica;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalEletronicaItem;
import br.com.cactusdigital.erp.fiscal.entity.SituacaoNotaFiscal;
import br.com.cactusdigital.erp.fiscal.mapper.FiscalMapper;
import br.com.cactusdigital.erp.fiscal.repository.NotaFiscalEletronicaRepository;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reflete a NF-e na venda, no estoque e no financeiro: cancelamento avisa o vendas-service (o aviso sai quando outra
 * NF-e da venda é autorizada); devolução AUTORIZADA devolve o saldo e abate os títulos da venda; o
 * ICMS-ST de venda AUTORIZADA vira título complementar (cancelado junto com a nota). Recuperação para a frente, sem
 * compensação: a SEFAZ já aceitou o documento, então a falha fica anotada na nota e é reprocessada (todo passo é
 * idempotente no destino). Nota de pedido da loja não passa por aqui: a loja já trata a própria devolução.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class IntegracaoNfeVendaService {

    private final NotaFiscalEletronicaRepository repository;
    private final IntegracaoVendaClient client;
    private final FiscalMapper mapper;

    /** Chamado depois de emitir/cancelar e pelo reprocessamento. Sem nada a fazer, só devolve a nota. */
    @Transactional
    public NotaFiscalEletronicaResponse integrar(Long notaId) {
        repository.buscarParaAtualizar(notaId);
        NotaFiscalEletronica nota = repository.findById(notaId)
                .orElseThrow(() -> NotFoundException.of("Nota fiscal eletrônica", notaId));
        boolean autorizada = nota.getSituacao() == SituacaoNotaFiscal.AUTORIZADA;
        boolean cancelada = nota.getSituacao() == SituacaoNotaFiscal.CANCELADA;
        boolean devolucao = nota.getNotaOrigemId() != null;
        if (nota.getVendaId() == null || nota.getPedidoId() != null || nota.getIntegradoEm() != null
                || !(devolucao ? autorizada : (autorizada || cancelada))) {
            return mapper.toResponse(nota);
        }
        boolean temSt = st(nota).signum() > 0;
        boolean substituiCancelada = !devolucao && autorizada
                && repository.findFirstByVendaIdAndSituacao(nota.getVendaId(), SituacaoNotaFiscal.CANCELADA).isPresent();
        if (!devolucao && autorizada && !temSt && !substituiCancelada) {
            return mapper.toResponse(nota);
        }
        try {
            if (devolucao) {
                estornarDevolucao(nota);
            } else if (autorizada) {
                if (temSt) {
                    cobrarSt(nota);
                }
                if (substituiCancelada) {
                    client.limparNfeCancelada(nota.getVendaId());
                }
            } else if (repository.findFirstByVendaIdAndSituacao(nota.getVendaId(), SituacaoNotaFiscal.AUTORIZADA).isEmpty()) {
                // com outra nota já autorizada para a venda, o título de ST é dela e não há o que avisar
                if (temSt) {
                    client.cancelarIcmsSt(nota.getVendaId());
                }
                client.avisarNfeCancelada(nota.getVendaId(), nota.getNumero(),
                        nota.getDataCancelamento() != null ? nota.getDataCancelamento() : Instant.now());
            }
            nota.setIntegradoEm(Instant.now());
            nota.setIntegracaoErro(null);
        } catch (RuntimeException ex) {
            log.error("NF-e #{}: venda/estoque/financeiro pendentes: {}", notaId, ex.getMessage());
            String erro = String.valueOf(ex.getMessage());
            nota.setIntegracaoErro(erro.length() > 500 ? erro.substring(0, 500) : erro);
        }
        return mapper.toResponse(nota);
    }

    private void cobrarSt(NotaFiscalEletronica nota) {
        IntegracaoVendaClient.Venda venda = client.buscarVenda(nota.getVendaId());
        if (!"CANCELADA".equals(venda.situacao())) {
            client.lancarIcmsSt(nota.getVendaId(), venda.empresaId(), venda.clienteId(), st(nota));
        }
    }

    private void estornarDevolucao(NotaFiscalEletronica nota) {
        IntegracaoVendaClient.Venda venda = client.buscarVenda(nota.getVendaId());
        if ("CANCELADA".equals(venda.situacao())) {
            return; // o cancelamento da venda já devolveu o estoque e cancelou os títulos
        }
        NotaFiscalEletronica original = repository.findById(nota.getNotaOrigemId())
                .orElseThrow(() -> NotFoundException.of("Nota fiscal eletrônica", nota.getNotaOrigemId()));
        // O abatimento parte do total com ST: o título de ST da venda precisa existir antes.
        if (st(original).signum() > 0) {
            client.lancarIcmsSt(nota.getVendaId(), venda.empresaId(), venda.clienteId(), st(original));
        }
        for (NotaFiscalEletronicaItem item : nota.getItens()) {
            Long deposito = deposito(venda, item);
            if (deposito != null) {
                client.entradaDevolucao(item.getId(), item.getProdutoId(), deposito, item.getQuantidade(),
                        "Devolução NF-e " + nota.getNumero() + " da venda #" + nota.getVendaId());
            }
        }
        BigDecimal devolvido = repository.buscarDevolucoesAtivas(original.getId()).stream()
                .filter(n -> n.getSituacao() == SituacaoNotaFiscal.AUTORIZADA)
                .map(NotaFiscalEletronica::getValorTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        client.ajustarValorVenda(nota.getVendaId(), original.getValorTotal().subtract(devolvido).max(BigDecimal.ZERO));
    }

    /** Depósito da linha da venda (mesmo produto, de preferência mesmo preço); nulo = item sem estoque. */
    private static Long deposito(IntegracaoVendaClient.Venda venda, NotaFiscalEletronicaItem item) {
        var doProduto = venda.itens().stream()
                .filter(i -> i.produtoId().equals(item.getProdutoId()) && i.depositoId() != null).toList();
        return doProduto.stream()
                .filter(i -> i.valorUnitario().compareTo(item.getValorUnitario()) == 0)
                .findFirst()
                .or(() -> doProduto.stream().findFirst())
                .map(IntegracaoVendaClient.Item::depositoId)
                .orElse(null);
    }

    private static BigDecimal st(NotaFiscalEletronica nota) {
        return nota.getItens().stream()
                .map(i -> i.getValorSt() == null ? BigDecimal.ZERO : i.getValorSt())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
