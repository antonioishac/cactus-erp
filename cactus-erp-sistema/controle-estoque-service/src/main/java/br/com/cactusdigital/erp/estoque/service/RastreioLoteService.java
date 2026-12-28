package br.com.cactusdigital.erp.estoque.service;

import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.estoque.dto.RastreioLoteResponse;
import br.com.cactusdigital.erp.estoque.entity.EstoqueMovimento;
import br.com.cactusdigital.erp.estoque.entity.Lote;
import br.com.cactusdigital.erp.estoque.entity.OrigemMovimentoEstoque;
import br.com.cactusdigital.erp.estoque.repository.EstoqueMovimentoRepository;
import br.com.cactusdigital.erp.estoque.repository.LoteRepository;
import br.com.cactusdigital.erp.estoque.repository.SaldoEstoqueLoteRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Rastreio de um lote pelo ledger (PRD-08). Os insumos são os da ordem de produção inteira: o estoque só liga o
 * consumo ao acabado pela observação da ordem, gravada pelo producao-service nos dois lançamentos.
 */
@Service
@RequiredArgsConstructor
public class RastreioLoteService {

    private final LoteRepository loteRepository;
    private final EstoqueMovimentoRepository movimentoRepository;
    private final SaldoEstoqueLoteRepository saldoLoteRepository;

    @Transactional(readOnly = true)
    public RastreioLoteResponse rastrear(Long loteId) {
        Lote lote = loteRepository.findById(loteId).orElseThrow(() -> NotFoundException.of("Lote", loteId));
        List<EstoqueMovimento> movimentos = movimentoRepository.findByLoteIdOrderByDataMovimentoAscIdAsc(loteId).stream()
                .filter(m -> EscopoEmpresa.permite(m.getDeposito().getEmpresaId())).toList();
        List<String> ordens = movimentos.stream()
                .filter(m -> m.getOrigemTipo() == OrigemMovimentoEstoque.PRODUCAO_ENTRADA)
                .map(EstoqueMovimento::getObservacao).filter(Objects::nonNull).distinct().toList();
        List<EstoqueMovimento> consumos = ordens.isEmpty() ? List.of()
                : movimentoRepository.findByOrigemTipoInAndObservacaoIn(List.of(OrigemMovimentoEstoque.PRODUCAO_CONSUMO,
                        OrigemMovimentoEstoque.ESTORNO_PRODUCAO_CONSUMO), ordens).stream()
                        .filter(m -> EscopoEmpresa.permite(m.getDeposito().getEmpresaId())).toList();
        List<RastreioLoteResponse.Saldo> saldos = saldoLoteRepository.findByLoteId(loteId).stream()
                .filter(s -> s.getQuantidade().signum() != 0 && EscopoEmpresa.permite(s.getDeposito().getEmpresaId()))
                .map(s -> new RastreioLoteResponse.Saldo(s.getDeposito().getNome(), s.getQuantidade())).toList();
        return new RastreioLoteResponse(lote.getId(), lote.getCodigo(), lote.getProdutoId(), lote.getDataValidade(),
                saldos, insumos(consumos),
                movimentos.stream().map(m -> new RastreioLoteResponse.Movimento(m.getDataMovimento(),
                        m.getTipoMovimento().name(), m.getOrigemTipo().name(), m.getOrigemId(),
                        m.getDeposito().getNome(), m.getQuantidade(), m.getObservacao())).toList());
    }

    static List<RastreioLoteResponse.Insumo> insumos(List<EstoqueMovimento> consumos) {
        Map<List<Object>, RastreioLoteResponse.Insumo> grupos = new LinkedHashMap<>();
        for (EstoqueMovimento m : consumos) {
            Long loteId = m.getLote() == null ? null : m.getLote().getId();
            BigDecimal quantidade = m.getOrigemTipo() == OrigemMovimentoEstoque.ESTORNO_PRODUCAO_CONSUMO
                    ? m.getQuantidade().negate() : m.getQuantidade();
            grupos.merge(Arrays.asList(m.getObservacao(), m.getProdutoId(), loteId),
                    new RastreioLoteResponse.Insumo(m.getObservacao(), m.getProdutoId(), loteId,
                            loteId == null ? null : m.getLote().getCodigo(), quantidade),
                    (a, b) -> new RastreioLoteResponse.Insumo(a.ordem(), a.produtoId(), a.loteId(), a.loteCodigo(),
                            a.quantidade().add(b.quantidade())));
        }
        return new ArrayList<>(grupos.values().stream().filter(i -> i.quantidade().signum() > 0).toList());
    }
}
