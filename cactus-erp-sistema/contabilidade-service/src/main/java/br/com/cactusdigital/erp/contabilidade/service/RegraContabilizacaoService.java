package br.com.cactusdigital.erp.contabilidade.service;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.contabilidade.dto.RegraContabilizacaoRequest;
import br.com.cactusdigital.erp.contabilidade.dto.RegraContabilizacaoResponse;
import br.com.cactusdigital.erp.contabilidade.entity.CentroCusto;
import br.com.cactusdigital.erp.contabilidade.entity.EventoContabil;
import br.com.cactusdigital.erp.contabilidade.entity.PlanoConta;
import br.com.cactusdigital.erp.contabilidade.entity.RegraContabilizacao;
import br.com.cactusdigital.erp.contabilidade.exception.ContabilidadeErrorCode;
import br.com.cactusdigital.erp.contabilidade.mapper.ContabilidadeMapper;
import br.com.cactusdigital.erp.contabilidade.repository.RegraContabilizacaoRepository;
import br.com.cactusdigital.erp.contabilidade.specification.RegraContabilizacaoSpecifications;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** CRUD das regras evento -> débito/crédito; só valida e persiste, quem as aplica é {@link ContabilizacaoService}. */
@Service
@RequiredArgsConstructor
public class RegraContabilizacaoService {

    private final RegraContabilizacaoRepository repository;
    private final PlanoContaService planoContaService;
    private final CentroCustoService centroCustoService;
    private final ContabilidadeMapper mapper;

    @Transactional(readOnly = true)
    public Page<RegraContabilizacaoResponse> listar(Long empresaId, EventoContabil evento, Situacao situacao, Pageable pageable) {
        return repository.findAll(RegraContabilizacaoSpecifications.filtrar(empresaId, evento, situacao), pageable)
                .map(mapper::toResponse);
    }

    @Transactional(readOnly = true)
    public RegraContabilizacaoResponse buscarPorId(Long id) {
        return mapper.toResponse(buscarEntidade(id));
    }

    @Transactional
    public RegraContabilizacaoResponse criar(RegraContabilizacaoRequest request) {
        if (repository.existsByEmpresaIdAndEvento(request.empresaId(), request.evento())) {
            throw new ConflictException(ContabilidadeErrorCode.REGRA_CONTABILIZACAO_DUPLICADA);
        }
        RegraContabilizacao regra = mapper.toEntity(request);
        resolverContas(regra, request);
        return mapper.toResponse(repository.save(regra));
    }

    /** Empresa e evento são a identidade da regra: ficam imutáveis; só contas, histórico e situação mudam. */
    @Transactional
    public RegraContabilizacaoResponse atualizar(Long id, RegraContabilizacaoRequest request) {
        RegraContabilizacao regra = buscarEntidade(id);
        if (!regra.getEmpresaId().equals(request.empresaId()) || regra.getEvento() != request.evento()) {
            throw new BusinessException(ContabilidadeErrorCode.REGRA_CONTABILIZACAO_DUPLICADA,
                    "Empresa e evento de uma regra não podem ser alterados — crie outra regra");
        }
        mapper.atualizar(request, regra);
        resolverContas(regra, request);
        return mapper.toResponse(regra);
    }

    @Transactional
    public void excluir(Long id) {
        repository.delete(buscarEntidade(id));
    }

    RegraContabilizacao buscarEntidade(Long id) {
        return repository.findById(id).orElseThrow(() -> NotFoundException.of("Regra de contabilização", id));
    }

    private void resolverContas(RegraContabilizacao regra, RegraContabilizacaoRequest request) {
        if (request.contaDebitoId().equals(request.contaCreditoId())) {
            throw new BusinessException(ContabilidadeErrorCode.REGRA_CONTABILIZACAO_CONTAS_IGUAIS);
        }
        regra.setContaDebito(validarConta(request.contaDebitoId(), request.empresaId()));
        regra.setContaCredito(validarConta(request.contaCreditoId(), request.empresaId()));
        regra.setCentroCusto(request.centroCustoId() == null ? null : validarCentroCusto(request.centroCustoId(), request.empresaId()));
    }

    private PlanoConta validarConta(Long contaId, Long empresaId) {
        PlanoConta conta = planoContaService.buscarEntidade(contaId);
        if (!conta.getEmpresaId().equals(empresaId)) {
            throw new BusinessException(ContabilidadeErrorCode.PLANO_CONTA_DE_OUTRA_EMPRESA);
        }
        if (!conta.isContaAnalitica()) {
            throw new BusinessException(ContabilidadeErrorCode.PLANO_CONTA_NAO_ANALITICA_PARA_LANCAMENTO);
        }
        return conta;
    }

    private CentroCusto validarCentroCusto(Long centroCustoId, Long empresaId) {
        CentroCusto centro = centroCustoService.buscarEntidade(centroCustoId);
        if (!centro.getEmpresaId().equals(empresaId)) {
            throw new BusinessException(ContabilidadeErrorCode.CENTRO_CUSTO_DE_OUTRA_EMPRESA);
        }
        return centro;
    }
}
