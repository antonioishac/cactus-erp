package br.com.cactusdigital.erp.estoque.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.estoque.dto.FechamentoEstoqueRequest;
import br.com.cactusdigital.erp.estoque.dto.FechamentoEstoqueResponse;
import br.com.cactusdigital.erp.estoque.entity.FechamentoEstoque;
import br.com.cactusdigital.erp.estoque.entity.OrigemMovimentoEstoque;
import br.com.cactusdigital.erp.estoque.exception.EstoqueErrorCode;
import br.com.cactusdigital.erp.estoque.repository.EstoqueMovimentoRepository;
import br.com.cactusdigital.erp.estoque.repository.FechamentoEstoqueRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Período fechado não muda mais: não se estorna lançamento datado dele nem se aplica inventário aberto nele. Fatos novos
 * (venda, compra, devolução, ajuste de hoje) seguem, porque entram no período aberto.
 */
@Service
@RequiredArgsConstructor
public class FechamentoEstoqueService {

    private static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");

    private static final Map<OrigemMovimentoEstoque, OrigemMovimentoEstoque> ESTORNADA = Map.of(
            OrigemMovimentoEstoque.ESTORNO_VENDA, OrigemMovimentoEstoque.VENDA,
            OrigemMovimentoEstoque.ESTORNO_VENDA_ONLINE, OrigemMovimentoEstoque.VENDA_ONLINE,
            OrigemMovimentoEstoque.ESTORNO_COMPRA, OrigemMovimentoEstoque.COMPRA,
            OrigemMovimentoEstoque.ESTORNO_PRODUCAO_CONSUMO, OrigemMovimentoEstoque.PRODUCAO_CONSUMO,
            OrigemMovimentoEstoque.ESTORNO_PRODUCAO_ENTRADA, OrigemMovimentoEstoque.PRODUCAO_ENTRADA,
            OrigemMovimentoEstoque.ESTORNO_COPRODUTO, OrigemMovimentoEstoque.PRODUCAO_COPRODUTO,
            OrigemMovimentoEstoque.ESTORNO_ORDEM_SERVICO, OrigemMovimentoEstoque.ORDEM_SERVICO);

    private final FechamentoEstoqueRepository repository;
    private final EstoqueMovimentoRepository movimentoRepository;

    @Transactional(readOnly = true)
    public List<FechamentoEstoqueResponse> historico(Long empresaId) {
        EscopoEmpresa.exigir(empresaId);
        return repository.findTop20ByEmpresaIdOrderByIdDesc(empresaId).stream().map(FechamentoEstoqueService::resposta)
                .toList();
    }

    @Transactional
    public FechamentoEstoqueResponse fechar(FechamentoEstoqueRequest request) {
        EscopoEmpresa.exigir(request.empresaId());
        if (request.dataLimite() != null && !request.dataLimite().isBefore(LocalDate.now(FUSO))) {
            throw new BusinessException(EstoqueErrorCode.FECHAMENTO_DATA_INVALIDA);
        }
        FechamentoEstoque fechamento = new FechamentoEstoque();
        fechamento.setEmpresaId(request.empresaId());
        fechamento.setDataLimite(request.dataLimite());
        fechamento.setObservacao(request.observacao());
        return resposta(repository.saveAndFlush(fechamento));
    }

    void exigirEstornoAberto(Long empresaId, OrigemMovimentoEstoque origem, Long origemId) {
        OrigemMovimentoEstoque original = ESTORNADA.get(origem);
        if (original != null && origemId != null) {
            movimentoRepository.findFirstByOrigemTipoAndOrigemId(original, origemId)
                    .ifPresent(m -> exigirAberto(empresaId, m.getDataMovimento()));
        }
    }

    void exigirAberto(Long empresaId, Instant data) {
        LocalDate dia = data.atZone(FUSO).toLocalDate();
        repository.findFirstByEmpresaIdOrderByIdDesc(empresaId)
                .map(FechamentoEstoque::getDataLimite)
                .filter(limite -> !dia.isAfter(limite))
                .ifPresent(limite -> {
                    throw new BusinessException(EstoqueErrorCode.PERIODO_FECHADO, "Estoque fechado até "
                            + DateTimeFormatter.ofPattern("dd/MM/yyyy").format(limite));
                });
    }

    private static FechamentoEstoqueResponse resposta(FechamentoEstoque f) {
        return new FechamentoEstoqueResponse(f.getId(), f.getEmpresaId(), f.getDataLimite(), f.getObservacao(),
                f.getDataCriacao(), f.getCriadoPor());
    }
}
