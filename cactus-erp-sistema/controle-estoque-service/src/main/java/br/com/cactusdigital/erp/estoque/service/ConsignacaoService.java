package br.com.cactusdigital.erp.estoque.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.estoque.dto.ConsignacaoRequest;
import br.com.cactusdigital.erp.estoque.dto.ConsignacaoResponse;
import br.com.cactusdigital.erp.estoque.dto.EstoqueMovimentoRequest;
import br.com.cactusdigital.erp.estoque.entity.Consignacao;
import br.com.cactusdigital.erp.estoque.entity.OrigemMovimentoEstoque;
import br.com.cactusdigital.erp.estoque.entity.SituacaoConsignacao;
import br.com.cactusdigital.erp.estoque.entity.TipoConsignacao;
import br.com.cactusdigital.erp.estoque.entity.TipoMovimentoEstoque;
import br.com.cactusdigital.erp.estoque.exception.EstoqueErrorCode;
import br.com.cactusdigital.erp.estoque.repository.ConsignacaoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import java.math.BigDecimal;

/**
 * Enviada: a remessa sai do saldo (como transferência, para não contar como consumo), a devolução volta e o acerto
 * (vendido pelo terceiro) não movimenta. Recebida: não entra no saldo até o acerto, quando vira entrada; a devolução
 * não movimenta. Sem documento fiscal.
 */
@Service
@RequiredArgsConstructor
public class ConsignacaoService {

    private final ConsignacaoRepository repository;
    private final EstoqueMovimentoService movimentoService;
    private final DepositoService depositoService;
    private final ControleProdutoService controleProdutoService;
    private final PlatformTransactionManager gerenciadorTransacao;

    @Transactional(readOnly = true)
    public Page<ConsignacaoResponse> listar(TipoConsignacao tipo, Pageable pageable) {
        return repository.buscar(tipo, EscopoEmpresa.restrita(), pageable).map(ConsignacaoService::resposta);
    }

    /** Sem {@code @Transactional}: o cadastro é consultado antes de abrir a transação de gravação. */
    public ConsignacaoResponse abrir(ConsignacaoRequest request, Long usuarioId) {
        TransactionTemplate transacao = new TransactionTemplate(gerenciadorTransacao);
        transacao.executeWithoutResult(s -> EscopoEmpresa.exigir(depositoService.buscarEntidade(request.depositoId())));
        controleProdutoService.exigirAtivos(java.util.List.of(request.produtoId()));
        return transacao.execute(s -> gravar(request, usuarioId));
    }

    private ConsignacaoResponse gravar(ConsignacaoRequest request, Long usuarioId) {
        Consignacao c = new Consignacao();
        c.setTipo(request.tipo());
        c.setProdutoId(request.produtoId());
        c.setDepositoId(request.depositoId());
        c.setParceiroNome(request.parceiroNome().trim());
        c.setQuantidade(request.quantidade());
        c.setValorUnitario(request.valorUnitario());
        c.setObservacao(request.observacao());
        repository.save(c);
        if (c.getTipo() == TipoConsignacao.ENVIADA) {
            c.setValorUnitario(movimentar(c, TipoMovimentoEstoque.TRANSFERENCIA_SAIDA, c.getQuantidade(), null,
                    OrigemMovimentoEstoque.CONSIGNACAO_REMESSA, usuarioId));
        }
        return resposta(c);
    }

    @Transactional
    public ConsignacaoResponse devolver(Long id, BigDecimal quantidade, Long usuarioId) {
        Consignacao c = pendente(id, quantidade);
        if (c.getTipo() == TipoConsignacao.ENVIADA) {
            movimentar(c, TipoMovimentoEstoque.TRANSFERENCIA_ENTRADA, quantidade, c.getValorUnitario(),
                    OrigemMovimentoEstoque.CONSIGNACAO_RETORNO, usuarioId);
        }
        c.setQuantidadeDevolvida(c.getQuantidadeDevolvida().add(quantidade));
        return encerrarSeZerou(c);
    }

    @Transactional
    public ConsignacaoResponse acertar(Long id, BigDecimal quantidade, Long usuarioId) {
        Consignacao c = pendente(id, quantidade);
        if (c.getTipo() == TipoConsignacao.RECEBIDA) {
            movimentar(c, TipoMovimentoEstoque.ENTRADA, quantidade, c.getValorUnitario(),
                    OrigemMovimentoEstoque.CONSIGNACAO_ACERTO, usuarioId);
        }
        c.setQuantidadeAcertada(c.getQuantidadeAcertada().add(quantidade));
        return encerrarSeZerou(c);
    }

    private Consignacao pendente(Long id, BigDecimal quantidade) {
        Consignacao c = repository.travar(id).orElseThrow(() -> NotFoundException.of("Consignação", id));
        EscopoEmpresa.exigir(depositoService.buscarEntidade(c.getDepositoId()));
        if (quantidade.compareTo(c.getQuantidadePendente()) > 0) {
            throw new BusinessException(EstoqueErrorCode.CONSIGNACAO_QUANTIDADE_INVALIDA);
        }
        return c;
    }

    private BigDecimal movimentar(Consignacao c, TipoMovimentoEstoque tipo, BigDecimal quantidade, BigDecimal custo,
            OrigemMovimentoEstoque origem, Long usuarioId) {
        return movimentoService.registrar(new EstoqueMovimentoRequest(c.getProdutoId(), c.getDepositoId(), null, null,
                tipo, null, quantidade, custo, origem, c.getId(), null, "Consignação: " + c.getParceiroNome()),
                usuarioId).custoUnitario();
    }

    private static ConsignacaoResponse encerrarSeZerou(Consignacao c) {
        if (c.getQuantidadePendente().signum() == 0) {
            c.setSituacao(SituacaoConsignacao.ENCERRADA);
        }
        return resposta(c);
    }

    private static ConsignacaoResponse resposta(Consignacao c) {
        return new ConsignacaoResponse(c.getId(), c.getTipo(), c.getProdutoId(), c.getDepositoId(), c.getParceiroNome(),
                c.getQuantidade(), c.getQuantidadeDevolvida(), c.getQuantidadeAcertada(), c.getQuantidadePendente(),
                c.getValorUnitario(), c.getSituacao());
    }
}
