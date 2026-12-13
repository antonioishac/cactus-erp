package br.com.cactusdigital.erp.financeiro.service;

import br.com.cactusdigital.erp.financeiro.dto.BaixaRecebivelRequest;
import br.com.cactusdigital.erp.financeiro.dto.ConciliacaoRecebivelRequest;
import br.com.cactusdigital.erp.financeiro.dto.RecebivelCartaoResponse;
import br.com.cactusdigital.erp.financeiro.entity.ModalidadeRecebivel;
import br.com.cactusdigital.erp.financeiro.entity.OrigemMovimentoCaixa;
import br.com.cactusdigital.erp.financeiro.entity.RecebivelCartao;
import br.com.cactusdigital.erp.financeiro.entity.SituacaoRecebivel;
import br.com.cactusdigital.erp.financeiro.entity.TipoMovimentoCaixa;
import br.com.cactusdigital.erp.financeiro.exception.FinanceiroErrorCode;
import br.com.cactusdigital.erp.financeiro.mapper.RecebivelMapper;
import br.com.cactusdigital.erp.financeiro.repository.RecebivelCartaoRepository;
import br.com.cactusdigital.erp.financeiro.specification.RecebivelCartaoSpecifications;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import java.math.RoundingMode;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Consulta paginada, baixa manual e conciliação simples dos recebíveis de cartão/PIX. */
@Service
@RequiredArgsConstructor
public class RecebivelCartaoService {

    private final RecebivelCartaoRepository repository;
    private final RecebivelMapper mapper;
    private final MovimentoCaixaBancoService movimentoService;

    @Transactional(readOnly = true)
    public Page<RecebivelCartaoResponse> listar(Long empresaId, SituacaoRecebivel situacao, ModalidadeRecebivel modalidade, String bandeira,
            String adquirente, String nsu, String autorizacao, String pdvDispositivoId, Long vendaRegistroId,
            LocalDate vencimentoDe, LocalDate vencimentoAte, LocalDate vendaDe, LocalDate vendaAte, Boolean conciliado, Pageable pageable) {
        return repository.findAll(RecebivelCartaoSpecifications.comFiltros(empresaId, situacao, modalidade, bandeira, adquirente, nsu,
                autorizacao, pdvDispositivoId, vendaRegistroId, vencimentoDe, vencimentoAte, vendaDe, vendaAte, conciliado), pageable)
                .map(mapper::toResponse);
    }

    @Transactional(readOnly = true)
    public RecebivelCartaoResponse buscarPorId(Long id) {
        return mapper.toResponse(obter(id));
    }

    @Transactional
    public RecebivelCartaoResponse baixar(Long id, BaixaRecebivelRequest request) {
        RecebivelCartao r = obter(id);
        if (r.getSituacao() == SituacaoRecebivel.CANCELADO) {
            throw new BusinessException(FinanceiroErrorCode.RECEBIVEL_CANCELADO);
        }
        if (r.getSituacao() == SituacaoRecebivel.RECEBIDO) {
            throw new BusinessException(FinanceiroErrorCode.RECEBIVEL_JA_RECEBIDO);
        }
        r.setSituacao(SituacaoRecebivel.RECEBIDO);
        r.setDataRecebimento(request.dataRecebimento());
        r.setValorRecebido((request.valorRecebido() != null ? request.valorRecebido() : r.getValorLiquido()).setScale(2, RoundingMode.HALF_UP));
        r.setContaBancariaId(request.contaBancariaId());
        r.setObservacaoBaixa(request.observacao());
        RecebivelCartao salvo = repository.save(r);
        if (salvo.getContaBancariaId() != null) {
            // Entrada do valor efetivamente recebido na conta informada. Só uma vez: a baixa recusa recebível já RECEBIDO.
            movimentoService.registrar(salvo.getContaBancariaId(), TipoMovimentoCaixa.ENTRADA, OrigemMovimentoCaixa.RECEBIVEL_CARTAO,
                    salvo.getId(), salvo.getValorRecebido(), salvo.getDataRecebimento(),
                    "Recebível " + salvo.getModalidade() + " " + salvo.getParcela() + "/" + salvo.getTotalParcelas()
                            + " (venda PDV " + salvo.getVendaRegistroId() + ")", null);
        }
        return mapper.toResponse(salvo);
    }

    @Transactional
    public RecebivelCartaoResponse conciliar(Long id, ConciliacaoRecebivelRequest request) {
        RecebivelCartao r = obter(id);
        if (r.getSituacao() != SituacaoRecebivel.RECEBIDO) {
            throw new BusinessException(FinanceiroErrorCode.RECEBIVEL_NAO_RECEBIDO_PARA_CONCILIAR);
        }
        if (r.isConciliado()) {
            throw new BusinessException(FinanceiroErrorCode.RECEBIVEL_JA_CONCILIADO);
        }
        r.setConciliado(true);
        r.setDataConciliacao(request.dataConciliacao());
        r.setReferenciaConciliacao(request.referencia());
        return mapper.toResponse(repository.save(r));
    }

    private RecebivelCartao obter(Long id) {
        return repository.findById(id).orElseThrow(() -> NotFoundException.of("Recebível de cartão", id));
    }
}
