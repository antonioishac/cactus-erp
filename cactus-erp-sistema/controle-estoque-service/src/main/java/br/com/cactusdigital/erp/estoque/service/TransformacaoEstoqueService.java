package br.com.cactusdigital.erp.estoque.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.estoque.dto.EstoqueMovimentoRequest;
import br.com.cactusdigital.erp.estoque.dto.TransformacaoRequest;
import br.com.cactusdigital.erp.estoque.dto.TransformacaoResponse;
import br.com.cactusdigital.erp.estoque.entity.OrigemMovimentoEstoque;
import br.com.cactusdigital.erp.estoque.entity.TipoMovimentoEstoque;
import br.com.cactusdigital.erp.estoque.entity.TransformacaoEstoque;
import br.com.cactusdigital.erp.estoque.entity.TransformacaoItem;
import br.com.cactusdigital.erp.estoque.exception.EstoqueErrorCode;
import br.com.cactusdigital.erp.estoque.repository.TransformacaoEstoqueRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Baixa um produto e dá entrada nos que saem dele, numa transação só, levando o custo baixado para os destinos (a
 * perda de rendimento encarece o que sobrou). Usa tipos de transferência para não contar como venda nem compra.
 */
@Service
@RequiredArgsConstructor
public class TransformacaoEstoqueService {

    private static final BigDecimal CEM = BigDecimal.valueOf(100);

    private final TransformacaoEstoqueRepository repository;
    private final EstoqueMovimentoService movimentoService;
    private final DepositoService depositoService;
    private final ControleProdutoService controleProdutoService;
    private final PlatformTransactionManager gerenciadorTransacao;

    @Transactional(readOnly = true)
    public Page<TransformacaoResponse> listar(Pageable pageable) {
        return repository.buscar(EscopoEmpresa.restrita(), pageable).map(TransformacaoEstoqueService::resposta);
    }

    /** Sem {@code @Transactional}: o cadastro é consultado antes de abrir a transação de gravação. */
    public TransformacaoResponse transformar(TransformacaoRequest request, Long usuarioId) {
        TransactionTemplate transacao = new TransactionTemplate(gerenciadorTransacao);
        transacao.executeWithoutResult(s -> EscopoEmpresa.exigir(depositoService.buscarEntidade(request.depositoId())));
        validar(request);
        // a origem pode estar inativa (é baixa); o que nasce da transformação é entrada nova
        controleProdutoService.exigirAtivos(request.itens().stream().map(i -> i.produtoId()).toList());
        return transacao.execute(s -> gravar(request, usuarioId));
    }

    private TransformacaoResponse gravar(TransformacaoRequest request, Long usuarioId) {
        TransformacaoEstoque t = new TransformacaoEstoque();
        t.setDepositoId(request.depositoId());
        t.setProdutoId(request.produtoId());
        t.setQuantidade(request.quantidade());
        t.setUsuarioId(usuarioId);
        t.setObservacao(request.observacao());
        repository.save(t);

        BigDecimal custo = movimentar(t, request.produtoId(), TipoMovimentoEstoque.TRANSFERENCIA_SAIDA,
                request.quantidade(), null, usuarioId);
        t.setCustoTotal(custo == null ? BigDecimal.ZERO
                : custo.multiply(request.quantidade()).setScale(6, RoundingMode.HALF_UP));

        BigDecimal somaQuantidades = request.itens().stream().map(TransformacaoRequest.Item::quantidade)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        for (TransformacaoRequest.Item item : request.itens()) {
            BigDecimal parte = item.percentualCusto() != null
                    ? t.getCustoTotal().multiply(item.percentualCusto()).divide(CEM, 6, RoundingMode.HALF_UP)
                    : t.getCustoTotal().multiply(item.quantidade()).divide(somaQuantidades, 6, RoundingMode.HALF_UP);
            BigDecimal unitario = parte.divide(item.quantidade(), 6, RoundingMode.HALF_UP);
            // origem sem custo: deixa o destino no custo médio que já tem, em vez de diluí-lo com zero
            movimentar(t, item.produtoId(), TipoMovimentoEstoque.TRANSFERENCIA_ENTRADA, item.quantidade(),
                    t.getCustoTotal().signum() == 0 ? null : unitario, usuarioId);
            t.getItens().add(new TransformacaoItem(item.produtoId(), item.quantidade(), unitario));
        }
        return resposta(t);
    }

    private static void validar(TransformacaoRequest request) {
        Set<Long> produtos = new HashSet<>();
        produtos.add(request.produtoId());
        if (!request.itens().stream().allMatch(i -> produtos.add(i.produtoId()))) {
            throw new BusinessException(EstoqueErrorCode.TRANSFORMACAO_PRODUTO_REPETIDO);
        }
        List<BigDecimal> percentuais = request.itens().stream().map(TransformacaoRequest.Item::percentualCusto)
                .filter(p -> p != null).toList();
        if (!percentuais.isEmpty() && (percentuais.size() != request.itens().size()
                || percentuais.stream().reduce(BigDecimal.ZERO, BigDecimal::add).compareTo(CEM) != 0)) {
            throw new BusinessException(EstoqueErrorCode.TRANSFORMACAO_RATEIO_INVALIDO);
        }
    }

    private BigDecimal movimentar(TransformacaoEstoque t, Long produtoId, TipoMovimentoEstoque tipo,
            BigDecimal quantidade, BigDecimal custo, Long usuarioId) {
        return movimentoService.registrar(new EstoqueMovimentoRequest(produtoId, t.getDepositoId(), null, null, tipo, null,
                quantidade, custo, OrigemMovimentoEstoque.TRANSFORMACAO, t.getId(), null,
                "Desmontagem/fracionamento #" + t.getId()), usuarioId).custoUnitario();
    }

    private static TransformacaoResponse resposta(TransformacaoEstoque t) {
        return new TransformacaoResponse(t.getId(), t.getDepositoId(), t.getProdutoId(), t.getQuantidade(),
                t.getCustoTotal(), t.getObservacao(), t.getDataCriacao(), t.getItens().stream()
                        .map(i -> new TransformacaoResponse.Item(i.getProdutoId(), i.getQuantidade(), i.getCustoUnitario()))
                        .toList());
    }
}
