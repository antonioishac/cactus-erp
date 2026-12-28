package br.com.cactusdigital.erp.contabilidade.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.contabilidade.dto.OrcamentoDtos.Linha;
import br.com.cactusdigital.erp.contabilidade.dto.OrcamentoDtos.Request;
import br.com.cactusdigital.erp.contabilidade.entity.Orcamento;
import br.com.cactusdigital.erp.contabilidade.entity.PlanoConta;
import br.com.cactusdigital.erp.contabilidade.entity.TipoContaContabil;
import br.com.cactusdigital.erp.contabilidade.exception.ContabilidadeErrorCode;
import br.com.cactusdigital.erp.contabilidade.repository.CentroCustoRepository;
import br.com.cactusdigital.erp.contabilidade.repository.OrcamentoRepository;
import br.com.cactusdigital.erp.contabilidade.repository.PartidaContabilRepository;
import br.com.cactusdigital.erp.contabilidade.repository.PlanoContaRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Orçamento mensal por conta de receita/despesa e a comparação com o realizado no razão. */
@Service
@RequiredArgsConstructor
public class OrcamentoService {

    private final OrcamentoRepository repository;
    private final PlanoContaRepository planoContaRepository;
    private final CentroCustoRepository centroCustoRepository;
    private final PartidaContabilRepository partidaContabilRepository;

    @Transactional
    public void definir(Request request) {
        PlanoConta conta = planoContaRepository.findById(request.contaId())
                .filter(c -> c.getEmpresaId().equals(request.empresaId()))
                .orElseThrow(() -> NotFoundException.of("Conta contábil", request.contaId()));
        if (conta.getTipo() != TipoContaContabil.RECEITA && conta.getTipo() != TipoContaContabil.DESPESA) {
            throw new BusinessException(ContabilidadeErrorCode.ORCAMENTO_CONTA_SEM_RESULTADO);
        }
        if (request.centroCustoId() != null) {
            centroCustoRepository.findById(request.centroCustoId())
                    .filter(c -> c.getEmpresaId().equals(request.empresaId()))
                    .orElseThrow(() -> NotFoundException.of("Centro de custo", request.centroCustoId()));
        }
        var competencia = request.competencia().atDay(1);
        var existente = repository.localizar(request.empresaId(), competencia, request.contaId(), request.centroCustoId());
        if (request.valor().signum() == 0) {
            existente.ifPresent(repository::delete);
            return;
        }
        Orcamento orcamento = existente.orElseGet(() -> Orcamento.builder()
                .empresaId(request.empresaId())
                .competencia(competencia)
                .contaId(request.contaId())
                .centroCustoId(request.centroCustoId())
                .build());
        orcamento.setValor(request.valor());
        repository.save(orcamento);
    }

    /** Meses cheios. Sem centro de custo, soma o orçado de todos os centros e o realizado total. */
    @Transactional(readOnly = true)
    public List<Linha> comparar(Long empresaId, YearMonth inicio, YearMonth fim, Long centroCustoId) {
        Map<Long, BigDecimal> orcado = repository.buscar(empresaId, inicio.atDay(1), fim.atDay(1), centroCustoId).stream()
                .collect(Collectors.toMap(Orcamento::getContaId, Orcamento::getValor, BigDecimal::add));
        Map<Long, Object[]> somas = partidaContabilRepository
                .somarDebitoCreditoPorCentro(empresaId, inicio.atDay(1), fim.atEndOfMonth(), centroCustoId).stream()
                .collect(Collectors.toMap(l -> (Long) l[0], Function.identity()));

        List<Linha> linhas = new ArrayList<>();
        for (PlanoConta conta : planoContaRepository.findByEmpresaIdOrderByCodigoAsc(empresaId)) {
            boolean receita = conta.getTipo() == TipoContaContabil.RECEITA;
            if ((!receita && conta.getTipo() != TipoContaContabil.DESPESA)
                    || (!orcado.containsKey(conta.getId()) && !somas.containsKey(conta.getId()))) {
                continue;
            }
            BigDecimal previsto = orcado.getOrDefault(conta.getId(), BigDecimal.ZERO);
            BigDecimal realizado = DreService.valor(somas.get(conta.getId()), receita);
            linhas.add(new Linha(conta.getId(), conta.getCodigo(), conta.getNome(), conta.getTipo(), previsto, realizado,
                    realizado.subtract(previsto), previsto.signum() == 0 ? null
                            : realizado.multiply(BigDecimal.valueOf(100)).divide(previsto, 1, RoundingMode.HALF_UP)));
        }
        return linhas;
    }
}
