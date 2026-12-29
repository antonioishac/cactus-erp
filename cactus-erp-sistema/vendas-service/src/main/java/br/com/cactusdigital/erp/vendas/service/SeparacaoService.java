package br.com.cactusdigital.erp.vendas.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.common.jpa.PaginatedFetchSupport;
import br.com.cactusdigital.erp.vendas.dto.ConferenciaRequest;
import br.com.cactusdigital.erp.vendas.dto.SeparacaoResponse;
import br.com.cactusdigital.erp.vendas.entity.SituacaoVenda;
import br.com.cactusdigital.erp.vendas.entity.VendaCabecalho;
import br.com.cactusdigital.erp.vendas.entity.VendaItem;
import br.com.cactusdigital.erp.vendas.exception.VendasErrorCode;
import br.com.cactusdigital.erp.vendas.repository.VendaCabecalhoRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Separação e conferência da venda confirmada. Não mexe em estoque: a baixa já ocorreu na confirmação. */
@Service
@RequiredArgsConstructor
public class SeparacaoService {

    private final VendaCabecalhoRepository repository;

    @Transactional(readOnly = true)
    public Page<SeparacaoResponse> pendentes(Pageable pageable) {
        Page<VendaCabecalho> pagina =
                repository.findBySituacaoAndSeparacaoConcluidaEmIsNull(SituacaoVenda.CONFIRMADA, pageable);
        return PaginatedFetchSupport.comColecoesCarregadas(
                pagina, VendaCabecalho::getId, repository::buscarComItens, SeparacaoService::resposta);
    }

    @Transactional
    public SeparacaoResponse conferir(Long vendaId, ConferenciaRequest request) {
        // lock: duas leituras/conclusões simultâneas da mesma venda são serializadas
        VendaCabecalho venda = repository.buscarParaAtualizar(vendaId)
                .orElseThrow(() -> NotFoundException.of("Venda", vendaId));
        // reenvio da fila offline cuja resposta se perdeu: já está como o pedido, não é erro
        if (request.concluir() && venda.getSeparacaoConcluidaEm() != null && request.itens().stream()
                .allMatch(lido -> venda.getItens().stream().anyMatch(i -> i.getId().equals(lido.itemId())
                        && i.getQuantidadeConferida() != null
                        && lido.quantidade().compareTo(i.getQuantidadeConferida()) == 0))) {
            return resposta(venda);
        }
        if (venda.getSituacao() != SituacaoVenda.CONFIRMADA || venda.getSeparacaoConcluidaEm() != null) {
            throw new ConflictException(VendasErrorCode.VENDA_SEPARACAO_INDISPONIVEL);
        }
        Map<Long, VendaItem> itens = venda.getItens().stream()
                .collect(Collectors.toMap(VendaItem::getId, Function.identity()));
        for (ConferenciaRequest.Item lido : request.itens()) {
            VendaItem item = itens.get(lido.itemId());
            if (item == null || lido.quantidade().compareTo(item.getQuantidade()) > 0) {
                throw new BusinessException(VendasErrorCode.VENDA_SEPARACAO_ITEM_INVALIDO);
            }
            item.setQuantidadeConferida(lido.quantidade());
        }
        if (request.concluir()) {
            boolean completa = venda.getItens().stream().allMatch(i -> i.getQuantidadeConferida() != null
                    && i.getQuantidadeConferida().compareTo(i.getQuantidade()) == 0);
            if (!completa) {
                throw new BusinessException(VendasErrorCode.VENDA_SEPARACAO_DIVERGENTE);
            }
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            venda.setSeparacaoConcluidaEm(LocalDateTime.now());
            venda.setSeparacaoUsuario(auth == null ? null : auth.getName());
        }
        return resposta(venda);
    }

    private static SeparacaoResponse resposta(VendaCabecalho venda) {
        return new SeparacaoResponse(venda.getId(), venda.getDataVenda(), venda.getClienteId(),
                venda.getSeparacaoConcluidaEm(), venda.getItens().stream()
                        .map(i -> new SeparacaoResponse.Item(i.getId(), i.getProdutoId(), i.getDepositoId(), i.getQuantidade(),
                                i.getQuantidadeConferida() == null ? BigDecimal.ZERO : i.getQuantidadeConferida()))
                        .toList());
    }
}
