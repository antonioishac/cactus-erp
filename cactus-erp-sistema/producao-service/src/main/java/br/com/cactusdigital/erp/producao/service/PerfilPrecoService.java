package br.com.cactusdigital.erp.producao.service;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.producao.dto.PerfilPrecoRequest;
import br.com.cactusdigital.erp.producao.dto.PerfilPrecoResponse;
import br.com.cactusdigital.erp.producao.entity.PerfilPreco;
import br.com.cactusdigital.erp.producao.exception.ProducaoErrorCode;
import br.com.cactusdigital.erp.producao.repository.PerfilPrecoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PerfilPrecoService {

    private final PerfilPrecoRepository repository;

    @Transactional(readOnly = true)
    public Page<PerfilPrecoResponse> listar(Long empresaId, Pageable pageable) {
        return repository.findByEmpresaId(empresaId, pageable).map(PerfilPrecoService::converter);
    }

    @Transactional
    public PerfilPrecoResponse criar(PerfilPrecoRequest request) {
        PerfilPreco perfil = new PerfilPreco();
        perfil.setEmpresaId(request.empresaId());
        preencher(perfil, request);
        return converter(repository.save(perfil));
    }

    @Transactional
    public PerfilPrecoResponse atualizar(Long id, PerfilPrecoRequest request) {
        PerfilPreco perfil = entidade(id);
        preencher(perfil, request);
        return converter(perfil);
    }

    @Transactional
    public void excluir(Long id) {
        repository.delete(entidade(id));
    }

    PerfilPreco entidade(Long id) {
        return repository.findById(id).orElseThrow(() -> NotFoundException.of("Perfil de preço", id));
    }

    private void preencher(PerfilPreco perfil, PerfilPrecoRequest request) {
        if (!CalculoPreco.somaValida(request.impostosPercentual(), request.taxasPercentual(), request.despesasPercentual(),
                request.lucroPercentual())) {
            throw new BusinessException(ProducaoErrorCode.PERFIL_SOMA_INVALIDA);
        }
        String nome = request.nome().trim();
        repository.findByEmpresaIdAndNome(perfil.getEmpresaId(), nome)
                .filter(outro -> !outro.getId().equals(perfil.getId()))
                .ifPresent(outro -> {
                    throw new ConflictException(ProducaoErrorCode.PERFIL_NOME_DUPLICADO);
                });
        perfil.setNome(nome);
        perfil.setImpostosPercentual(request.impostosPercentual());
        perfil.setTaxasPercentual(request.taxasPercentual());
        perfil.setDespesasPercentual(request.despesasPercentual());
        perfil.setLucroPercentual(request.lucroPercentual());
        perfil.setSituacao(request.situacao() != null ? request.situacao() : Situacao.ATIVO);
    }

    private static PerfilPrecoResponse converter(PerfilPreco p) {
        return new PerfilPrecoResponse(p.getId(), p.getEmpresaId(), p.getNome(), p.getImpostosPercentual(),
                p.getTaxasPercentual(), p.getDespesasPercentual(), p.getLucroPercentual(), p.getSituacao());
    }
}
