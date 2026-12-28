package br.com.cactusdigital.erp.os.service;

import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.os.dto.OsAberturaRequest;
import br.com.cactusdigital.erp.os.dto.OsContratoRequest;
import br.com.cactusdigital.erp.os.dto.OsContratoResponse;
import br.com.cactusdigital.erp.os.dto.OsProdutoServicoRequest;
import br.com.cactusdigital.erp.os.entity.OsContrato;
import br.com.cactusdigital.erp.os.entity.TipoItemOs;
import br.com.cactusdigital.erp.os.repository.OsContratoRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class OsContratoService {

    private final OsContratoRepository repository;
    private final OsStatusService osStatusService;
    private final OsAberturaService osAberturaService;

    @Transactional(readOnly = true)
    public Page<OsContratoResponse> listar(Pageable pageable) {
        return repository.findAll(pageable).map(this::paraResposta);
    }

    @Transactional
    public OsContratoResponse criar(OsContratoRequest request) {
        OsContrato contrato = OsContrato.builder().empresaId(request.empresaId()).build();
        preencher(contrato, request);
        return paraResposta(repository.save(contrato));
    }

    /** A empresa do contrato não muda depois de criado. */
    @Transactional
    public OsContratoResponse atualizar(Long id, OsContratoRequest request) {
        OsContrato contrato = bloquear(id);
        preencher(contrato, request);
        return paraResposta(contrato);
    }

    public List<Long> idsVencidos() {
        return repository.idsVencidos(LocalDate.now());
    }

    /**
     * Abre a OS do contrato se estiver vencido e leva a próxima data para o futuro: períodos atrasados viram uma OS só.
     *
     * @return {@code true} se abriu.
     */
    @Transactional
    public boolean gerar(Long id) {
        OsContrato contrato = bloquear(id);
        LocalDate hoje = LocalDate.now();
        LocalDate vencimento = contrato.getProximaData();
        if (!contrato.isAtivo() || vencimento.isAfter(hoje)) {
            return false;
        }
        Long osId = osAberturaService.criar(new OsAberturaRequest(contrato.getOsStatus().getId(), contrato.getEmpresaId(),
                contrato.getClienteId(), contrato.getColaboradorId(), "CT" + contrato.getId(), hoje, null, vencimento, null,
                null, null, null, contrato.getDescricao())).id();
        if (contrato.getValor().signum() > 0) {
            osAberturaService.adicionarItem(osId, new OsProdutoServicoRequest(
                    TipoItemOs.SERVICO, null, contrato.getDescricao(), BigDecimal.ONE, contrato.getValor(), null));
        }
        int periodos = 1;
        while (!vencimento.plusMonths((long) periodos * contrato.getIntervaloMeses()).isAfter(hoje)) {
            periodos++;
        }
        contrato.setProximaData(vencimento.plusMonths((long) periodos * contrato.getIntervaloMeses()));
        return true;
    }

    private void preencher(OsContrato contrato, OsContratoRequest r) {
        contrato.setClienteId(r.clienteId());
        contrato.setColaboradorId(r.colaboradorId());
        contrato.setOsStatus(osStatusService.buscarEntidade(r.osStatusId()));
        contrato.setDescricao(r.descricao().trim());
        contrato.setValor(r.valor() != null ? r.valor() : BigDecimal.ZERO);
        contrato.setIntervaloMeses(r.intervaloMeses());
        contrato.setProximaData(r.proximaData());
        contrato.setAtivo(r.ativo());
    }

    private OsContratoResponse paraResposta(OsContrato c) {
        return new OsContratoResponse(c.getId(), c.getEmpresaId(), c.getClienteId(), c.getColaboradorId(),
                c.getOsStatus().getId(), c.getDescricao(), c.getValor(), c.getIntervaloMeses(), c.getProximaData(), c.isAtivo());
    }

    private OsContrato bloquear(Long id) {
        return repository.buscarParaAtualizar(id).orElseThrow(() -> NotFoundException.of("Contrato de OS", id));
    }
}
