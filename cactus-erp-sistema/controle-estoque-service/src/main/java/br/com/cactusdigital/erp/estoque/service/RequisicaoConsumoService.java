package br.com.cactusdigital.erp.estoque.service;

import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.estoque.dto.ConsumoCentroCustoResponse;
import br.com.cactusdigital.erp.estoque.dto.EstoqueMovimentoRequest;
import br.com.cactusdigital.erp.estoque.dto.RequisicaoConsumoRequest;
import br.com.cactusdigital.erp.estoque.dto.RequisicaoConsumoResponse;
import br.com.cactusdigital.erp.estoque.entity.OrigemMovimentoEstoque;
import br.com.cactusdigital.erp.estoque.entity.RequisicaoConsumo;
import br.com.cactusdigital.erp.estoque.entity.RequisicaoConsumoItem;
import br.com.cactusdigital.erp.estoque.entity.SituacaoRequisicaoConsumo;
import br.com.cactusdigital.erp.estoque.entity.TipoMovimentoEstoque;
import br.com.cactusdigital.erp.estoque.exception.EstoqueErrorCode;
import br.com.cactusdigital.erp.estoque.repository.RequisicaoConsumoRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Pedir não mexe no estoque; atender baixa todos os itens numa transação só, ao custo do momento. */
@Service
@RequiredArgsConstructor
public class RequisicaoConsumoService {

    private static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");

    private final RequisicaoConsumoRepository repository;
    private final EstoqueMovimentoService movimentoService;
    private final DepositoService depositoService;

    @Transactional(readOnly = true)
    public Page<RequisicaoConsumoResponse> listar(Long empresaId, Pageable pageable) {
        EscopoEmpresa.exigir(empresaId);
        return repository.buscar(empresaId, PageRequest.of(pageable.getPageNumber(), pageable.getPageSize()))
                .map(RequisicaoConsumoService::resposta);
    }

    @Transactional(readOnly = true)
    public List<ConsumoCentroCustoResponse> resumo(Long empresaId, LocalDate de, LocalDate ate) {
        EscopoEmpresa.exigir(empresaId);
        return repository.resumo(empresaId, de.atStartOfDay(FUSO).toInstant(), ate.plusDays(1).atStartOfDay(FUSO).toInstant());
    }

    @Transactional
    public RequisicaoConsumoResponse solicitar(RequisicaoConsumoRequest request) {
        EscopoEmpresa.exigir(depositoService.buscarEntidade(request.depositoId()));
        RequisicaoConsumo r = new RequisicaoConsumo();
        r.setDepositoId(request.depositoId());
        r.setCentroCustoId(request.centroCustoId());
        r.setCentroCustoNome(request.centroCustoNome());
        r.setObservacao(request.observacao());
        request.itens().forEach(i -> r.getItens().add(new RequisicaoConsumoItem(i.produtoId(), i.quantidade(), null)));
        return resposta(repository.saveAndFlush(r));
    }

    @Transactional
    public RequisicaoConsumoResponse atender(Long id, Long usuarioId) {
        RequisicaoConsumo r = solicitada(id);
        BigDecimal total = BigDecimal.ZERO;
        for (RequisicaoConsumoItem item : r.getItens()) {
            BigDecimal custo = movimentoService.registrar(new EstoqueMovimentoRequest(item.getProdutoId(), r.getDepositoId(),
                    null, null, TipoMovimentoEstoque.SAIDA, null, item.getQuantidade(), null,
                    OrigemMovimentoEstoque.CONSUMO_INTERNO, r.getId(), null,
                    "Consumo interno #" + r.getId()), usuarioId).custoUnitario();
            item.setCustoUnitario(custo);
            if (custo != null) {
                total = total.add(custo.multiply(item.getQuantidade()));
            }
        }
        r.setCustoTotal(total.setScale(6, RoundingMode.HALF_UP));
        r.setSituacao(SituacaoRequisicaoConsumo.ATENDIDA);
        r.setDataAtendimento(Instant.now());
        return resposta(r);
    }

    @Transactional
    public RequisicaoConsumoResponse cancelar(Long id) {
        RequisicaoConsumo r = solicitada(id);
        r.setSituacao(SituacaoRequisicaoConsumo.CANCELADA);
        return resposta(r);
    }

    private RequisicaoConsumo solicitada(Long id) {
        RequisicaoConsumo r = repository.travar(id).orElseThrow(() -> NotFoundException.of("Requisição de consumo", id));
        EscopoEmpresa.exigir(depositoService.buscarEntidade(r.getDepositoId()));
        if (r.getSituacao() != SituacaoRequisicaoConsumo.SOLICITADA) {
            throw new ConflictException(EstoqueErrorCode.REQUISICAO_SITUACAO_INVALIDA);
        }
        return r;
    }

    private static RequisicaoConsumoResponse resposta(RequisicaoConsumo r) {
        return new RequisicaoConsumoResponse(r.getId(), r.getDepositoId(), r.getCentroCustoId(), r.getCentroCustoNome(),
                r.getSituacao(), r.getObservacao(), r.getCustoTotal(), r.getDataCriacao(), r.getCriadoPor(),
                r.getDataAtendimento(), r.getItens().stream()
                        .map(i -> new RequisicaoConsumoResponse.Item(i.getProdutoId(), i.getQuantidade(), i.getCustoUnitario()))
                        .toList());
    }
}
