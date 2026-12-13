package br.com.cactusdigital.erp.financeiro.service;

import br.com.cactusdigital.erp.financeiro.dto.TaxaAdquirenciaRequest;
import br.com.cactusdigital.erp.financeiro.dto.TaxaAdquirenciaResponse;
import br.com.cactusdigital.erp.financeiro.entity.ModalidadeRecebivel;
import br.com.cactusdigital.erp.financeiro.entity.TaxaAdquirencia;
import br.com.cactusdigital.erp.financeiro.exception.FinanceiroErrorCode;
import br.com.cactusdigital.erp.financeiro.mapper.RecebivelMapper;
import br.com.cactusdigital.erp.financeiro.repository.TaxaAdquirenciaRepository;
import br.com.cactusdigital.erp.financeiro.specification.TaxaAdquirenciaSpecifications;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Cadastro de taxa/prazo de adquirência por empresa × bandeira × modalidade e a resolução usada na geração dos recebíveis. */
@Service
@RequiredArgsConstructor
public class TaxaAdquirenciaService {

    private final TaxaAdquirenciaRepository repository;
    private final RecebivelMapper mapper;

    @Transactional(readOnly = true)
    public Page<TaxaAdquirenciaResponse> listar(Long empresaId, String bandeira, ModalidadeRecebivel modalidade, Boolean ativo, Pageable pageable) {
        return repository.findAll(TaxaAdquirenciaSpecifications.comFiltros(empresaId, bandeira, modalidade, ativo), pageable).map(mapper::toResponse);
    }

    @Transactional(readOnly = true)
    public TaxaAdquirenciaResponse buscarPorId(Long id) {
        return mapper.toResponse(obter(id));
    }

    @Transactional
    public TaxaAdquirenciaResponse criar(TaxaAdquirenciaRequest request) {
        String bandeira = TaxaAdquirencia.normalizarBandeira(request.bandeira());
        if (repository.existsByEmpresaIdAndBandeiraAndModalidade(request.empresaId(), bandeira, request.modalidade())) {
            throw new BusinessException(FinanceiroErrorCode.TAXA_ADQUIRENCIA_DUPLICADA);
        }
        return mapper.toResponse(repository.save(TaxaAdquirencia.builder()
                .empresaId(request.empresaId())
                .bandeira(bandeira)
                .modalidade(request.modalidade())
                .percentualTaxa(request.percentualTaxa())
                .prazoDias(request.prazoDias())
                .build()));
    }

    @Transactional
    public TaxaAdquirenciaResponse atualizar(Long id, TaxaAdquirenciaRequest request) {
        TaxaAdquirencia taxa = obter(id);
        String bandeira = TaxaAdquirencia.normalizarBandeira(request.bandeira());
        if (repository.existsByEmpresaIdAndBandeiraAndModalidadeAndIdNot(request.empresaId(), bandeira, request.modalidade(), id)) {
            throw new BusinessException(FinanceiroErrorCode.TAXA_ADQUIRENCIA_DUPLICADA);
        }
        taxa.setEmpresaId(request.empresaId());
        taxa.setBandeira(bandeira);
        taxa.setModalidade(request.modalidade());
        taxa.setPercentualTaxa(request.percentualTaxa());
        taxa.setPrazoDias(request.prazoDias());
        return mapper.toResponse(repository.save(taxa));
    }

    @Transactional
    public void inativar(Long id) {
        TaxaAdquirencia taxa = obter(id);
        taxa.setAtivo(false);
        repository.save(taxa);
    }

    /**
     * Taxa específica da bandeira; se não houver, a padrão ("TODAS") da modalidade; se também não houver, vazio
     * (o recebível sai com taxa 0 e prazo padrão).
     */
    @Transactional(readOnly = true)
    public Optional<TaxaAdquirencia> resolver(Long empresaId, String bandeira, ModalidadeRecebivel modalidade) {
        String normalizada = TaxaAdquirencia.normalizarBandeira(bandeira);
        Optional<TaxaAdquirencia> especifica = repository.findByEmpresaIdAndBandeiraAndModalidadeAndAtivoTrue(empresaId, normalizada, modalidade);
        if (especifica.isPresent() || TaxaAdquirencia.BANDEIRA_PADRAO.equals(normalizada)) {
            return especifica;
        }
        return repository.findByEmpresaIdAndBandeiraAndModalidadeAndAtivoTrue(empresaId, TaxaAdquirencia.BANDEIRA_PADRAO, modalidade);
    }

    private TaxaAdquirencia obter(Long id) {
        return repository.findById(id).orElseThrow(() -> NotFoundException.of("Taxa de adquirência", id));
    }
}
