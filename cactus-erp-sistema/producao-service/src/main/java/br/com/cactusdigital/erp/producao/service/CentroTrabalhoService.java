package br.com.cactusdigital.erp.producao.service;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.producao.dto.CentroTrabalhoDto;
import br.com.cactusdigital.erp.producao.entity.CentroTrabalho;
import br.com.cactusdigital.erp.producao.exception.ProducaoErrorCode;
import br.com.cactusdigital.erp.producao.repository.CentroTrabalhoRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Centro em uso não é excluído: é inativado. */
@Service
@RequiredArgsConstructor
public class CentroTrabalhoService {

    private final CentroTrabalhoRepository repository;

    @Transactional(readOnly = true)
    public List<CentroTrabalhoDto> listar(Long empresaId) {
        return repository.findByEmpresaIdOrderByNome(empresaId).stream().map(CentroTrabalhoService::converter).toList();
    }

    @Transactional
    public CentroTrabalhoDto salvar(Long id, CentroTrabalhoDto dto) {
        CentroTrabalho centro = id == null ? new CentroTrabalho() : entidade(id, dto.empresaId());
        if (repository.existsByEmpresaIdAndNomeAndIdNot(dto.empresaId(), dto.nome().trim(), id == null ? 0L : id)) {
            throw new BusinessException(ProducaoErrorCode.CENTRO_NOME_DUPLICADO);
        }
        centro.setEmpresaId(dto.empresaId());
        centro.setNome(dto.nome().trim());
        centro.setCapacidadeHorasDia(dto.capacidadeHorasDia());
        centro.setCustoHora(dto.custoHora());
        centro.setSituacao(dto.situacao() != null ? dto.situacao() : Situacao.ATIVO);
        return converter(repository.save(centro));
    }

    CentroTrabalho entidade(Long id, Long empresaId) {
        return repository.findById(id).filter(c -> c.getEmpresaId().equals(empresaId))
                .orElseThrow(() -> NotFoundException.of("Centro de trabalho", id));
    }

    private static CentroTrabalhoDto converter(CentroTrabalho c) {
        return new CentroTrabalhoDto(c.getId(), c.getEmpresaId(), c.getNome(), c.getCapacidadeHorasDia(), c.getCustoHora(),
                c.getSituacao());
    }
}
