package br.com.cactusdigital.erp.estoque.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.estoque.dto.BaixaBloqueioRequest;
import br.com.cactusdigital.erp.estoque.dto.BloqueioRequest;
import br.com.cactusdigital.erp.estoque.dto.BloqueioResponse;
import br.com.cactusdigital.erp.estoque.dto.EstoqueMovimentoRequest;
import br.com.cactusdigital.erp.estoque.entity.BloqueioEstoque;
import br.com.cactusdigital.erp.estoque.entity.OrigemMovimentoEstoque;
import br.com.cactusdigital.erp.estoque.entity.SaldoEstoque;
import br.com.cactusdigital.erp.estoque.entity.SituacaoBloqueio;
import br.com.cactusdigital.erp.estoque.entity.SituacaoInspecao;
import br.com.cactusdigital.erp.estoque.entity.TipoMovimentoEstoque;
import br.com.cactusdigital.erp.estoque.exception.EstoqueErrorCode;
import br.com.cactusdigital.erp.estoque.repository.BloqueioEstoqueRepository;
import br.com.cactusdigital.erp.estoque.repository.InspecaoQualidadeRepository;
import br.com.cactusdigital.erp.estoque.repository.SaldoEstoqueRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

/** Bloqueios de saldo. Ordem de travamento: saldo → bloqueio (como nas reservas). */
@Service
@RequiredArgsConstructor
public class BloqueioEstoqueService {

    private final BloqueioEstoqueRepository repository;
    private final SaldoEstoqueRepository saldoRepository;
    private final EstoqueMovimentoService movimentoService;
    private final InspecaoQualidadeRepository inspecaoRepository;

    @Transactional(readOnly = true)
    public Page<BloqueioResponse> listar(Long produtoId, Long depositoId, SituacaoBloqueio situacao, Pageable pageable) {
        return repository.buscar(produtoId, depositoId, situacao, EscopoEmpresa.restrita(), pageable).map(BloqueioEstoqueService::resposta);
    }

    @Transactional
    public BloqueioResponse bloquear(BloqueioRequest request) {
        SaldoEstoque saldo = saldo(request.produtoId(), request.depositoId());
        if (request.quantidade().compareTo(saldo.getQuantidadeDisponivel()) > 0) {
            throw new BusinessException(EstoqueErrorCode.SALDO_INSUFICIENTE, "Disponível para bloqueio: "
                    + saldo.getQuantidadeDisponivel().max(BigDecimal.ZERO).stripTrailingZeros().toPlainString());
        }
        saldo.setQuantidadeBloqueada(saldo.getQuantidadeBloqueada().add(request.quantidade()));
        BloqueioEstoque bloqueio = new BloqueioEstoque();
        bloqueio.setProdutoId(request.produtoId());
        bloqueio.setDepositoId(request.depositoId());
        bloqueio.setMotivo(request.motivo());
        bloqueio.setObservacao(request.observacao());
        bloqueio.setQuantidade(request.quantidade());
        return resposta(repository.save(bloqueio));
    }

    @Transactional
    public BloqueioResponse liberar(Long id, BaixaBloqueioRequest request) {
        return resposta(baixar(id, request.quantidade(), false).bloqueio());
    }

    /** Sai do bloqueio e vira movimento de PERDA, na mesma transação. */
    @Transactional
    public BloqueioResponse descartar(Long id, BaixaBloqueioRequest request, Long usuarioId) {
        Baixa baixa = baixar(id, request.quantidade(), true);
        BloqueioEstoque b = baixa.bloqueio();
        movimentoService.registrar(new EstoqueMovimentoRequest(b.getProdutoId(), b.getDepositoId(), b.getLoteId(), null,
                TipoMovimentoEstoque.PERDA, null, baixa.quantidade(), null, OrigemMovimentoEstoque.DESCARTE_BLOQUEIO,
                b.getId(), request.aprovadorId(), "Descarte de " + b.getMotivo().name().toLowerCase()), usuarioId);
        return resposta(b);
    }

    private record Baixa(BloqueioEstoque bloqueio, BigDecimal quantidade) {
    }

    private Baixa baixar(Long id, BigDecimal pedida, boolean descarte) {
        Object[] chave = repository.chave(id).stream().findFirst()
                .orElseThrow(() -> NotFoundException.of("Bloqueio de estoque", id));
        SaldoEstoque saldo = saldo((Long) chave[0], (Long) chave[1]);
        if (inspecaoRepository.existsByBloqueioIdAndSituacao(id, SituacaoInspecao.PENDENTE)) {
            throw new BusinessException(EstoqueErrorCode.BLOQUEIO_QUANTIDADE_INVALIDA,
                    "Saldo em inspeção: aprove ou reprove no Controle de qualidade");
        }
        BloqueioEstoque bloqueio = repository.travar(id)
                .orElseThrow(() -> NotFoundException.of("Bloqueio de estoque", id));
        BigDecimal pendente = bloqueio.getQuantidadePendente();
        BigDecimal quantidade = pedida != null ? pedida : pendente;
        if (pendente.signum() <= 0 || quantidade.compareTo(pendente) > 0) {
            throw new BusinessException(EstoqueErrorCode.BLOQUEIO_QUANTIDADE_INVALIDA);
        }
        if (descarte) {
            bloqueio.setQuantidadeDescartada(bloqueio.getQuantidadeDescartada().add(quantidade));
        } else {
            bloqueio.setQuantidadeLiberada(bloqueio.getQuantidadeLiberada().add(quantidade));
        }
        if (bloqueio.getQuantidadePendente().signum() == 0) {
            bloqueio.setSituacao(SituacaoBloqueio.ENCERRADO);
        }
        saldo.setQuantidadeBloqueada(saldo.getQuantidadeBloqueada().subtract(quantidade));
        return new Baixa(bloqueio, quantidade);
    }

    private SaldoEstoque saldo(Long produtoId, Long depositoId) {
        SaldoEstoque saldo = saldoRepository.buscarParaAtualizar(produtoId, depositoId).orElseThrow(() ->
                new BusinessException(EstoqueErrorCode.SALDO_INSUFICIENTE, "Produto sem saldo nesse depósito"));
        EscopoEmpresa.exigir(saldo.getDeposito());
        return saldo;
    }

    private static BloqueioResponse resposta(BloqueioEstoque b) {
        return new BloqueioResponse(b.getId(), b.getProdutoId(), b.getDepositoId(), b.getMotivo(), b.getObservacao(),
                b.getQuantidade(), b.getQuantidadeLiberada(), b.getQuantidadeDescartada(), b.getQuantidadePendente(),
                b.getSituacao(), b.getDataCriacao());
    }
}
